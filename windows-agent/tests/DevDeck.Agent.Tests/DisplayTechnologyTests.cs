using Xunit;

public class DisplayTechnologyTests {
    [Theory]
    [InlineData(0u, 0u)]
    [InlineData(6u, 6u)]
    [InlineData(11u, 11u)]
    [InlineData(13u, 13u)]
    [InlineData(0x80000000u, 0x80000000u)]
    [InlineData(uint.MaxValue, uint.MaxValue)]
    [InlineData(int.MinValue, 0x80000000u)]
    [InlineData(-1, uint.MaxValue)]
    [InlineData(6, 6u)]
    public void PreservesDocumentedUnsignedAndSignedProviderBits(object input, uint expected) =>
        Assert.Equal(expected, WindowsDisplays.OutputTechnology(input));

    [Theory]
    [InlineData(null)]
    [InlineData("2147483648")]
    [InlineData(2147483648L)]
    [InlineData(6.0)]
    public void MissingOrUnexpectedWmiTypesRemainUnknown(object? input) =>
        Assert.Null(WindowsDisplays.OutputTechnology(input));
}
