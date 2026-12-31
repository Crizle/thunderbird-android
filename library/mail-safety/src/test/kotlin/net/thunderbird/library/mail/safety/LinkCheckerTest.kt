package net.thunderbird.library.mail.safety

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import org.junit.Test

class LinkCheckerTest {
    private val testSubject = LinkChecker()

    @Test
    fun `link text with other site should cause a warning`() {
        val result = testSubject.check(
            url = "https://login.attacker.example/a?b=1&c=2",
            messageHtml = """<a href="https://LOGIN.attacker.example/a?b=1&amp;c=2">""" +
                "https://www.bank.example/login</a>",
        )

        assertThat(result.warning).isEqualTo(
            LinkWarning.DifferentHost(shownHost = "www.bank.example", actualHost = "login.attacker.example"),
        )
    }

    @Test
    fun `link text with bare host name should cause a warning`() {
        val result = testSubject.check("https://evil.example/", """<a href="https://evil.example">paypal.com</a>""")

        assertThat(result.warning).isEqualTo(LinkWarning.DifferentHost("paypal.com", "evil.example"))
    }

    @Test
    fun `other subdomain of the same site should be fine`() {
        val result = testSubject.check(
            url = "https://click.shop.co.uk/x",
            messageHtml = """<a href="https://click.shop.co.uk/x">www.shop.co.uk</a>""",
        )

        assertThat(result.warning).isNull()
    }

    @Test
    fun `different companies below the same public suffix should cause a warning`() {
        val result = testSubject.check("https://evil.co.uk/", """<a href="https://evil.co.uk/">www.shop.co.uk</a>""")

        assertThat(result.warning).isEqualTo(LinkWarning.DifferentHost("www.shop.co.uk", "evil.co.uk"))
    }

    @Test
    fun `ordinary words and file names should be fine`() {
        val html = """
            <a href="https://files.example/1">Read more</a>
            <a href="https://files.example/1">report.pdf</a>
            <a href="https://files.example/1">README.md</a>
        """.trimIndent()

        assertThat(testSubject.check("https://files.example/1", html).warning).isNull()
    }

    @Test
    fun `text of other links should be ignored`() {
        val html = """<a href="https://a.example/">A</a> <a href="https://b.example/">https://www.b.example</a>"""

        assertThat(testSubject.check("https://a.example/", html).warning).isNull()
    }

    @Test
    fun `user name in address should cause a warning`() {
        val result = testSubject.check("https://bank.example@evil.example/", messageHtml = null)

        assertThat(result.warning).isEqualTo(LinkWarning.HiddenHost("evil.example"))
    }

    @Test
    fun `numeric address should cause a warning`() {
        assertThat(testSubject.check("http://192.0.2.7/a", null).warning).isEqualTo(LinkWarning.IpAddress("192.0.2.7"))
    }

    @Test
    fun `Cyrillic letters in Latin name should cause a warning`() {
        val result = testSubject.check("https://p\u0430ypal.com/", messageHtml = null)

        assertThat(result.warning).isEqualTo(LinkWarning.LookAlikeHost("p\u0430ypal.com"))
    }

    @Test
    fun `name made only of look-alike letters should cause a warning`() {
        // "apple" with Cyrillic letters
        val result = testSubject.check("https://\u0430\u0440\u0440\u04CF\u0435.com/", messageHtml = null)

        assertThat(result.warning!!).isInstanceOf<LinkWarning.LookAlikeHost>()
    }

    @Test
    fun `real international names should be fine`() {
        assertThat(testSubject.check("https://президент.рф/", null).warning).isNull()
        assertThat(testSubject.check("https://münchen.de/", null).warning).isNull()
    }

    @Test
    fun `tracking parameters should be removed`() {
        val result = testSubject.check("https://a.example/p?id=1&utm_source=x&b=%20c&fbclid=9#part", null)

        assertThat(result.url).isEqualTo("https://a.example/p?id=1&b=%20c#part")
    }

    @Test
    fun `question mark should be removed with the last parameter`() {
        assertThat(testSubject.check("https://a.example/p?utm_source=x", null).url).isEqualTo("https://a.example/p")
    }

    @Test
    fun `address without tracking parameters should stay the same`() {
        val url = "https://a.example/p?q=ä b&&x"

        assertThat(testSubject.check(url, null).url).isEqualTo(url)
    }

    @Test
    fun `other schemes should not be changed`() {
        val url = "mailto:user@domain.example?subject=utm_a&utm_source=1"

        assertThat(testSubject.check(url, null)).isEqualTo(LinkCheckResult(url, warning = null))
    }
}
