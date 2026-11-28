package com.lifeanchor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LocalSpaceTest {
    @Test fun accountIdentityIsStableAndIsolatedByProjectAndUser() {
        val project = "https://one.supabase.co"
        val user = "00000000-0000-0000-0000-00000000000a"
        val other = "00000000-0000-0000-0000-00000000000b"
        val space = accountSpace(project, user)
        assertEquals(space, accountSpace(project, user.uppercase()))
        assertNotEquals(space, accountSpace(project, other))
        assertNotEquals(space, accountSpace("https://two.supabase.co", user))
        assertFalse(space.contains(user))
    }

    @Test fun legacyFilesBelongToThePhoneProfileEvenIfAnAccountSignsIn() {
        val phone = LocalSpace.forAccount(null)
        val cloud = LocalSpace.forAccount(accountSpace("https://one.supabase.co", "00000000-0000-0000-0000-00000000000a"))
        assertEquals("", phone.suffix)
        assertFalse(cloud.usesLegacyFiles)
        assertNotEquals(phone.suffix, cloud.suffix)
    }
}
