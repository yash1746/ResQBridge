package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ResQDatabase
import com.example.data.local.UserPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthResult
import com.example.data.repository.GoogleSignInOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun newGoogleUserNeedsProfileThenLogsInDirectlyOnReturn() = runBlocking {
        // Brand new Google user must be prompted for profile completion
        val outcome1 = repository.evaluateGoogleUser(
            email = "NewUser@Example.com",
            fullName = "Jordan Rider",
            providerUid = "uidNew001"
        )
        assertTrue(outcome1 is GoogleSignInOutcome.NeedsProfileCompletion)
        assertNull(preferences.activeUserId.first())
        val pending = outcome1 as GoogleSignInOutcome.NeedsProfileCompletion
        assertNull(pending.existingUserId)

        // Complete profile with required + optional info
        val completed = repository.completeGoogleProfile(
            email = pending.email,
            providerUid = pending.providerUid,
            existingUserId = pending.existingUserId,
            fullName = "Jordan Rider",
            age = 29,
            phone = "5551234567",
            contactName = "Taylor",
            contactRelation = "Sister",
            contactPhone = "5559876543",
            vehicleMakeModel = "Toyota Corolla",
            vehiclePlate = "ABC123",
            vehicleColor = "Silver",
            vehicleType = "Car"
        )
        assertTrue(completed is AuthResult.Success)
        val savedUser = (completed as AuthResult.Success).user
        assertEquals(savedUser.userId, preferences.activeUserId.first())

        // Log out and sign in again with Google -> must skip onboarding and log right in
        repository.logout()
        val outcome2 = repository.evaluateGoogleUser(
            email = "newuser@example.com",
            fullName = "Jordan Rider",
            providerUid = "uidNew001"
        )
        assertTrue(outcome2 is GoogleSignInOutcome.ExistingUser)
        assertEquals(savedUser.userId, preferences.activeUserId.first())
    }

    @Test
    fun existingIncompleteGoogleUserIsPromptedAndUpgradedWithoutLosingId() = runBlocking {
        val legacy = (repository.signInWithGoogle(
            email = "incomplete@example.com",
            fullName = "Sam",
            providerUid = "uidLegacy"
        ) as AuthResult.Success).user
        repository.logout()

        val outcome = repository.evaluateGoogleUser(
            email = "incomplete@example.com",
            fullName = "Sam",
            providerUid = "uidLegacy"
        )
        assertTrue(outcome is GoogleSignInOutcome.NeedsProfileCompletion)
        val pending = outcome as GoogleSignInOutcome.NeedsProfileCompletion
        assertEquals(legacy.userId, pending.existingUserId)

        val upgraded = repository.completeGoogleProfile(
            email = pending.email,
            providerUid = pending.providerUid,
            existingUserId = pending.existingUserId,
            fullName = "Sam Rivera",
            age = 34,
            phone = "5552223333",
            contactName = "",
            contactRelation = "",
            contactPhone = "",
            vehicleMakeModel = "",
            vehiclePlate = "",
            vehicleColor = "",
            vehicleType = "Car"
        )
        assertTrue(upgraded is AuthResult.Success)
        assertEquals(legacy.userId, (upgraded as AuthResult.Success).user.userId)
        assertEquals(34, upgraded.user.age)
    }

    @Test
    fun deletedAndRecreatedFirebaseAccountRepromptsForProfileDetails() = runBlocking {
        // Initial account creation & completion
        val first = repository.completeGoogleProfile(
            email = "driver@example.com",
            providerUid = "firebaseUidOld111",
            existingUserId = null,
            fullName = "Old Driver",
            age = 31,
            phone = "5551112222",
            contactName = "",
            contactRelation = "",
            contactPhone = "",
            vehicleMakeModel = "",
            vehiclePlate = "",
            vehicleColor = "",
            vehicleType = "Car"
        )
        assertTrue(first is AuthResult.Success)
        val oldUser = (first as AuthResult.Success).user
        repository.logout()

        // Simulate user deleted in Firebase Console and re-created (new UID, same email)
        val afterDelete = repository.evaluateGoogleUser(
            email = "driver@example.com",
            fullName = "New Driver",
            providerUid = "firebaseUidNew222",
            isNewUser = true
        )
        assertTrue(afterDelete is GoogleSignInOutcome.NeedsProfileCompletion)
        val pending = afterDelete as GoogleSignInOutcome.NeedsProfileCompletion
        assertNull(pending.existingUserId)

        // Saving the new profile succeeds cleanly without email UNIQUE conflict
        val recreated = repository.completeGoogleProfile(
            email = pending.email,
            providerUid = pending.providerUid,
            existingUserId = null,
            fullName = "New Driver",
            age = 26,
            phone = "5559998888",
            contactName = "",
            contactRelation = "",
            contactPhone = "",
            vehicleMakeModel = "",
            vehiclePlate = "",
            vehicleColor = "",
            vehicleType = "Car"
        )
        assertTrue(recreated is AuthResult.Success)
        assertTrue((recreated as AuthResult.Success).user.userId != oldUser.userId)
    }
}
