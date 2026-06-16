using System.Security.Cryptography;
using System.Text;
using SyncAlarm.ApiClient.Auth;
using Xunit;

namespace SyncAlarm.ApiClient.Tests;

public class PkceTests
{
    [Fact]
    public void Create_ChallengeIsS256OfVerifier()
    {
        var (verifier, challenge) = Pkce.Create();
        var expected = Pkce.Base64Url(SHA256.HashData(Encoding.ASCII.GetBytes(verifier)));
        Assert.Equal(expected, challenge);
    }

    [Fact]
    public void Base64Url_IsUrlSafeWithoutPadding()
    {
        var s = Pkce.Base64Url(new byte[] { 251, 255, 191, 0, 1 });
        Assert.DoesNotContain('+', s);
        Assert.DoesNotContain('/', s);
        Assert.DoesNotContain('=', s);
    }

    [Fact]
    public void Create_VerifiersAreRandom()
        => Assert.NotEqual(Pkce.Create().Verifier, Pkce.Create().Verifier);
}
