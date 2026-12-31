package net.thunderbird.library.mail.safety

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.Test

class SenderCheckerTest {
    private val testSubject = SenderChecker()

    @Test
    fun `ordinary message should be fine`() {
        assertThat(check(authenticationResults = "mx.example; dkim=pass; spf=pass; dmarc=pass")).isNull()
    }

    @Test
    fun `message without any results should be fine`() {
        assertThat(check(authenticationResults = null)).isNull()
    }

    @Test
    fun `other address in name should cause a warning`() {
        assertThat(check(name = "Support <help@bank.example>", address = "x@evil.example"))
            .isEqualTo(SenderWarning.DifferentAddress("help@bank.example", "x@evil.example"))
    }

    @Test
    fun `address of the same site in name should be fine`() {
        assertThat(check(name = "help@bank.example", address = "noreply@mail.bank.example")).isNull()
    }

    @Test
    fun `failed DMARC should cause a warning`() {
        assertThat(check(authenticationResults = "mx.example;\r\n spf=pass; dmarc=fail (p=NONE) header.from=x"))
            .isEqualTo(SenderWarning.FailedVerification("company.example"))
    }

    @Test
    fun `failed SPF alone should be fine`() {
        assertThat(check(authenticationResults = "mx.example; spf=fail; dkim=pass")).isNull()
        assertThat(check(authenticationResults = "mx.example; spf=fail; dkim=fail; dmarc=pass")).isNull()
    }

    @Test
    fun `failed SPF and DKIM should cause a warning`() {
        assertThat(check(authenticationResults = "mx.example; spf=fail smtp.mailfrom=a; dkim=fail"))
            .isEqualTo(SenderWarning.FailedVerification("company.example"))
    }

    @Test
    fun `text in comments should be ignored`() {
        assertThat(check(authenticationResults = "mx.example; dkim=pass (dmarc=fail)")).isNull()
    }

    @Test
    fun `replies to free mailbox should cause a warning`() {
        assertThat(check(replyTo = listOf("company.support@gmail.com")))
            .isEqualTo(SenderWarning.PrivateReplyAddress("company.support@gmail.com"))
    }

    @Test
    fun `replies from one free mailbox to another should be fine`() {
        assertThat(check(address = "me@outlook.com", replyTo = listOf("me@gmail.com"))).isNull()
    }

    @Test
    fun `look-alike domain should cause a warning`() {
        assertThat(
            check(address = "x@b\u0430nk.example"),
        ).isEqualTo(SenderWarning.LookAlikeAddress("b\u0430nk.example"))
    }

    private fun check(
        name: String? = "Company",
        address: String = "news@company.example",
        replyTo: List<String> = emptyList(),
        authenticationResults: String? = null,
    ) = testSubject.check(name, address, replyTo, listOfNotNull(authenticationResults))
}
