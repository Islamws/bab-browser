package com.islamws.bab

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSignInTest {

    @Test
    fun googlesOwnSignInIsHandedToABrowser() {
        assertTrue(GoogleSignIn.isSignIn("https://accounts.google.com/signin/v2/identifier"))
        assertTrue(GoogleSignIn.isSignIn("https://accounts.youtube.com/accounts/SetSID"))
        assertTrue(GoogleSignIn.isSignIn("https://myaccount.google.com/security"))
    }

    @Test
    fun anOrdinaryGooglePageStaysInBab() {
        assertFalse(GoogleSignIn.isSignIn("https://www.google.com/search?q=bab"))
        assertFalse(GoogleSignIn.isSignIn("https://mail.google.com/mail/u/0"))
        assertFalse(GoogleSignIn.isSignIn("https://drive.google.com/drive"))
    }

    @Test
    fun aLookAlikeHostIsNotGoogles() {
        assertFalse(GoogleSignIn.isSignIn("https://accounts.google.com.evil.example/signin"))
        assertFalse(GoogleSignIn.isSignIn("https://notaccounts.google.com/signin"))
    }

    @Test
    fun nothingAtAllIsNotASignIn() {
        assertFalse(GoogleSignIn.isSignIn(null))
        assertFalse(GoogleSignIn.isSignIn(""))
    }
}
