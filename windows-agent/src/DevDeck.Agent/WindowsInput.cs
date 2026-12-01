using System.Runtime.InteropServices;

[System.Runtime.Versioning.SupportedOSPlatform("windows")]
internal static class WindowsInput
{
    private const uint InputKeyboard = 1;
    private const uint KeyUp = 0x0002;
    private const ushort Control = 0x11;
    private const ushort Shift = 0x10;
    private const ushort Alt = 0x12;

    [DllImport("user32.dll", SetLastError = true)]
    private static extern uint SendInput(uint count, Input[] inputs, int size);

    [DllImport("user32.dll")]
    private static extern short GetAsyncKeyState(int key);

    internal static bool SendGHelperProfileKey(ushort functionKey)
    {
        if (new[] { Control, Shift, Alt }.Any(key => GetAsyncKeyState(key) < 0)) return false;
        var inputs = new[]
        {
            Key(Control), Key(Shift), Key(Alt), Key(functionKey),
            Key(functionKey, KeyUp), Key(Alt, KeyUp), Key(Shift, KeyUp), Key(Control, KeyUp)
        };
        return SendInput((uint)inputs.Length, inputs, Marshal.SizeOf<Input>()) == (uint)inputs.Length;
    }

    internal static bool SendMediaKey(ushort virtualKey)
    {
        var inputs = new[] { Key(virtualKey), Key(virtualKey, KeyUp) };
        return SendInput((uint)inputs.Length, inputs, Marshal.SizeOf<Input>()) == (uint)inputs.Length;
    }

    private static Input Key(ushort key, uint flags = 0) => new()
    {
        Type = InputKeyboard,
        Union = new InputUnion { Keyboard = new KeyboardInput { VirtualKey = key, Flags = flags } }
    };

    [StructLayout(LayoutKind.Sequential)]
    private struct Input
    {
        internal uint Type;
        internal InputUnion Union;
    }

    [StructLayout(LayoutKind.Explicit, Size = 32)]
    private struct InputUnion
    {
        [FieldOffset(0)] internal KeyboardInput Keyboard;
        [FieldOffset(0)] internal MouseInput Mouse;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct KeyboardInput
    {
        internal ushort VirtualKey;
        internal ushort ScanCode;
        internal uint Flags;
        internal uint Time;
        internal nint ExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct MouseInput
    {
        internal int X;
        internal int Y;
        internal uint Data;
        internal uint Flags;
        internal uint Time;
        internal nint ExtraInfo;
    }
}
