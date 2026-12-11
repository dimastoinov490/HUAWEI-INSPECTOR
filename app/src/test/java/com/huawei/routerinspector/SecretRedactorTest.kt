package com.huawei.routerinspector

import com.huawei.routerinspector.scanner.SecretRedactor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretRedactorTest {
    @Test fun redactsCommonCredentialsAndBearer() {
        listOf("password=synthetic-secret", "Authorization: Bearer synthetic-token", "{\"csrfToken\":\"synthetic-csrf\"}", "?sessionId=synthetic-session", "https://synthetic-user:synthetic-pass@router.invalid/a?api_key=synthetic-key").forEach {
            val output = SecretRedactor.redact(it)
            listOf("synthetic-secret", "synthetic-token", "synthetic-csrf", "synthetic-session", "synthetic-user", "synthetic-pass", "synthetic-key").forEach { secret -> assertFalse("leaked $secret from $output", output.contains(secret)) }
        }
    }
    @Test fun handlesHtmlJsCssXmlJsonNestedValuesAndPhones() {
        val fixtures = listOf(
            "<input name=\"password\" value=\"synthetic-html\">",
            "const password = 'synthetic-js';",
            ".wifi { password: synthetic-css; }",
            "<x:root xmlns:x=\"urn:test\"><x:WifiPassword><nested>synthetic-xml</nested></x:WifiPassword></x:root>",
            "{\"outer\":{\"password\":\"synthetic-json\"},\"phone\":\"+1 (202) 555-0184\"}"
        )
        val all = fixtures.joinToString("\n") { SecretRedactor.redact(it) }
        listOf("synthetic-html", "synthetic-js", "synthetic-css", "synthetic-xml", "synthetic-json", "202) 555-0184").forEach { assertFalse("leaked $it", all.contains(it)) }
        assertTrue(all.contains("[REDACTED]"))
    }
}
