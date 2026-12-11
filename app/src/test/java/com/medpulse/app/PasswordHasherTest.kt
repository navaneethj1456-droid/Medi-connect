package com.medpulse.app

import com.medpulse.app.data.auth.PasswordHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {

    @Test
    fun hashAndVerify_validatesCorrectPasswordAndRejectsWrongPassword() {
        val saltA = PasswordHasher.generateSaltHex()
        val saltB = PasswordHasher.generateSaltHex()
        assertNotEquals(saltA, saltB)

        val hash = PasswordHasher.hashPassword("MedPulse@123", saltA)
        assertTrue(PasswordHasher.verify("MedPulse@123", saltA, hash))
        assertFalse(PasswordHasher.verify("WrongPass", saltA, hash))
        assertFalse(PasswordHasher.verify("MedPulse@123", saltB, hash))
    }
}
