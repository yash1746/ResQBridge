package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ResQDatabase
import com.example.data.local.UserPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleAuthRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: ResQDatabase
    private lateinit var preferences: UserPreferences
    private lateinit var repository: AuthRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ResQDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = UserPreferences(context)
        repository = AuthRepository(
            userDao = db.userDao(),
            contactDao = db.emergencyContactDao(),
            vehicleDao = db.vehicleDao(),
            preferences = preferences
        )
    }

    @After
    fun teardown() {
        runBlocking { preferences.setActiveUserId(null) }
        db.close()
    }

    @Test
    fun googleSignInCreatesLocalAccountAndPreventsPasswordLogin() = runBlocking {
        val firstSignIn = repository.signInWithGoogle(
            email = "Driver@Example.com",
            fullName = "Alex Driver",
            providerUid = "firebaseUid123456"
        )
        assertTrue(firstSignIn is AuthResult.Success)
        val created = (firstSignIn as AuthResult.Success).user
        assertEquals("driver@example.com", created.email)
        assertEquals("Alex Driver", created.fullName)
        assertEquals(AuthRepository.GOOGLE_AUTH_NO_PASSWORD, created.passwordHash)
        assertEquals(created.userId, preferences.activeUserId.first())

        // Repeat Google sign-in reuses the same local user record
        val secondSignIn = repository.signInWithGoogle(
            email = "driver@example.com",
            fullName = "Alex Driver",
            providerUid = "differentUid"
        )
        assertTrue(secondSignIn is AuthResult.Success)
        assertEquals(created.userId, (secondSignIn as AuthResult.Success).user.userId)

        // Email/password login must clearly direct Google-only users to Google Sign-In
        val passwordAttempt = repository.login("driver@example.com", "anypassword")
        assertTrue(passwordAttempt is AuthResult.Error)
        assertTrue((passwordAttempt as AuthResult.Error).message.contains("Google Sign-In"))
    }
}
