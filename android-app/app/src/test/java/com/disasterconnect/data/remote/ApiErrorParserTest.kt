package com.disasterconnect.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiErrorParserTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = true
        isLenient = true
    }

    private val parser = ApiErrorParser(json)

    @Test
    fun `parses standard openapi error envelope`() {
        val raw = """{"error":{"code":"INVALID_CREDENTIALS","message":"Wrong email or password"}}"""
        val parsed = parser.parseHttpBody(401, raw)

        assertEquals("INVALID_CREDENTIALS", parsed.code)
        assertEquals("Wrong email or password", parsed.message)
        assertTrue(parsed.isUnauthorized)
        assertFalse(parsed.isNetworkError)
    }

    @Test
    fun `falls back gracefully on malformed error body`() {
        val parsed = parser.parseHttpBody(409, "not-json")

        assertEquals(null, parsed.code)
        assertEquals("This resource conflicts with an existing record.", parsed.message)
        assertFalse(parsed.isUnauthorized)
    }
}
