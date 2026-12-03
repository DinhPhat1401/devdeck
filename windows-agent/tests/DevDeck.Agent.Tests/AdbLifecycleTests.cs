using System.Text.Json;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.Logging.Abstractions;
using Xunit;

public sealed class AdbLifecycleTests : IDisposable
{
    private readonly string _directory = Path.Combine(Path.GetTempPath(), "devdeck-adb-" + Guid.NewGuid().ToString("N"));
    private readonly Fake _adb = new();
    private AdbTunnelManager Manager() => new(new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string,string?> {
        ["DEVDECK_ADB_SELECTION_FILE"] = Path.Combine(_directory, "selection.json"), ["DEVDECK_ADB_USB_PORT"] = "8444"
    }).Build(), NullLogger<AdbTunnelManager>.Instance, _adb);
    private void Seed(AdbSelection selection) {
        Directory.CreateDirectory(_directory); File.WriteAllText(Path.Combine(_directory, "selection.json"), JsonSerializer.Serialize(selection, new JsonSerializerOptions(JsonSerializerDefaults.Web)));
    }
    [Fact] public void SecondRuntimeCannotOwnTheSameProfileAndOwnershipIsReleasedOnDispose() {
        using (var first = Manager()) Assert.Throws<IOException>(() => Manager());
        using var restarted = Manager();
        Assert.False(restarted.Status().available);
    }
    [Fact] public async Task UnknownPhonesAreNeverAutomaticallySelected() {
        using var manager = Manager(); await manager.Check(default); Assert.Empty(_adb.Calls); Assert.False(manager.Status().deviceSelected);
    }
    [Fact] public async Task ExplicitRegistrationPersistsApprovalAndRestoresAfterDisconnect() {
        using var manager = Manager(); await manager.Register(new("phone", 8444, 8444), default);
        Assert.True(manager.Status().available); Assert.Equal(1, _adb.Creates);
        _adb.Mapping = null; await manager.Check(default); Assert.Equal(2, _adb.Creates);
        Assert.True(manager.Status().available);
        var stored = File.ReadAllText(Path.Combine(_directory, "selection.json")); Assert.Contains("\"mappingOwned\":true", stored);
    }
    [Theory] [InlineData(false, false)] [InlineData(false, true)] [InlineData(true, true)]
    public async Task UnownedOrInterruptedMappingIsNeverClaimedOrRemoved(bool owned, bool intent) {
        Seed(new("phone", 8444, 8444, owned, Intent: intent)); _adb.Mapping = "tcp:8444";
        using var manager = Manager(); await manager.Check(default); Assert.Equal("OwnershipConflict", manager.Status().state);
        await manager.Disconnect(default); Assert.Equal(0, _adb.Removes); Assert.Equal(0, _adb.Creates);
    }
    [Fact] public async Task DifferentTargetMappingIsLeftUntouched() {
        Seed(new("phone", 8444, 8444, true)); _adb.Mapping = "tcp:9999";
        using var manager = Manager(); await manager.Check(default); await manager.Disconnect(default);
        Assert.Equal("tcp:9999", _adb.Mapping); Assert.Equal(0, _adb.Removes);
    }
    [Fact] public async Task ReplacingDisabledPhoneCannotDiscardUnresolvedOwnership() {
        Seed(new("previous-phone", 8444, 8444, true, Approved: false));
        using var manager = Manager();
        await Assert.ThrowsAsync<InvalidOperationException>(() => manager.Register(new("new-phone", 8444, 8444), default));
        Assert.Empty(_adb.Calls); Assert.Contains("previous-phone", File.ReadAllText(Path.Combine(_directory, "selection.json")));
    }
    [Fact] public async Task WirelessOrUnauthorizedSelectedTransportCannotCreateMapping() {
        _adb.Physical = false; using var manager = Manager();
        await Assert.ThrowsAsync<InvalidOperationException>(() => manager.Register(new("phone", 8444, 8444), default)); Assert.Equal(0, _adb.Creates);
    }
    [Fact] public async Task ConcurrentRegistrationsCreateOnlyOneMapping() {
        using var manager = Manager(); await Task.WhenAll(Enumerable.Range(0, 8).Select(_ => manager.Register(new("phone", 8444, 8444), default)));
        Assert.Equal(1, _adb.Creates);
    }
    [Fact] public async Task DisableSurvivesManagerRestartWithoutRemovingUnrelatedPorts() {
        using (var manager = Manager()) { await manager.Register(new("phone", 8444, 8444), default); await manager.Disconnect(default); }
        using var restarted = Manager(); await restarted.Check(default); Assert.False(restarted.Status().available);
        Assert.Equal(1, _adb.Removes); Assert.Equal(1, _adb.Creates);
    }
    [Fact] public async Task LostCreateAcknowledgementLeavesDurableIntentAndRefusesReplay() {
        _adb.LoseCreateAcknowledgement = true; using var manager = Manager();
        await manager.Register(new("phone", 8444, 8444), default);
        Assert.Equal("MappingUnconfirmed", manager.Status().state);
        await manager.Check(default); Assert.Equal("OwnershipConflict", manager.Status().state);
        Assert.Equal(1, _adb.Creates); Assert.Equal(0, _adb.Removes);
        Assert.Contains("\"intent\":true", File.ReadAllText(Path.Combine(_directory, "selection.json")));
    }
    [Fact] public async Task FailedOwnershipCommitCleansUpOnlyFreshVerifiedMapping() {
        using var manager = Manager();
        string path = Path.Combine(_directory, "selection.json");
        _adb.AfterCreate = () => File.SetAttributes(path, FileAttributes.ReadOnly);
        try {
            await Assert.ThrowsAnyAsync<Exception>(() => manager.Register(new("phone", 8444, 8444), default));
            Assert.Null(_adb.Mapping); Assert.Equal(1, _adb.Removes);
        } finally { if (File.Exists(path)) File.SetAttributes(path, FileAttributes.Normal); }
    }
    [Theory] [InlineData("127.0.0.1", false)] [InlineData("8.8.8.8", false)] [InlineData("192.168.3.4", true)] [InlineData("172.16.0.1", true)] [InlineData("fc00::1", true)]
    public void LanPolicyRequiresPrivateAddresses(string address, bool expected) => Assert.Equal(expected, WindowsNetworkPolicy.IsPrivate(System.Net.IPAddress.Parse(address)));
    public void Dispose() { if (Directory.Exists(_directory)) Directory.Delete(_directory, true); }
    private sealed class Fake : IAdbCommands {
        internal readonly List<string[]> Calls = [];
        internal string? Mapping; internal bool Physical = true; internal int Creates, Removes; internal bool LoseCreateAcknowledgement; internal Action? AfterCreate;
        public Task<AdbResult> Run(IReadOnlyList<string> args, CancellationToken token) {
            Calls.Add(args.ToArray());
            if (args.Contains("wait-for-usb-device")) return Task.FromResult(new AdbResult(Physical ? 0 : -1, "", ""));
            if (args.Contains("--list")) return Task.FromResult(new AdbResult(0, Mapping == null ? "" : "UsbFfs tcp:8444 " + Mapping, ""));
            if (args.Contains("--no-rebind")) { Creates++; Mapping = "tcp:8444"; AfterCreate?.Invoke(); if (LoseCreateAcknowledgement) return Task.FromResult(new AdbResult(-1, "", "Acknowledgement lost")); }
            if (args.Contains("--remove")) { Removes++; Mapping = null; }
            return Task.FromResult(new AdbResult(0, "", ""));
        }
    }
}
