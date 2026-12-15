package com.rcfitness.app.workout

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rcfitness.app.MainActivity
import com.rcfitness.app.data.FitnessDatabase
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutForegroundServiceInstrumentedTest {
    private lateinit var context: Context
    private lateinit var database: FitnessDatabase

    @Before
    fun createIsolatedDatabase() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        database = FitnessDatabase.configureBuilder(
            Room.inMemoryDatabaseBuilder(context, FitnessDatabase::class.java)
        ).build()
        WorkoutForegroundService.databaseProvider = { database }
    }

    @After
    fun closeIsolatedDatabase() {
        context.stopService(Intent(context, WorkoutForegroundService::class.java))
        WorkoutForegroundService.databaseProvider = null
        database.close()
    }

    @Test
    fun finishCommandWithoutAnActiveSessionReturnsAndStopsCleanly() {
        val activity = ActivityScenario.launch(MainActivity::class.java)
        val responseLatch = CountDownLatch(1)
        val response = AtomicReference<Bundle?>()
        val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
            override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                response.set(resultData)
                responseLatch.countDown()
            }
        }

        try {
            val intent = Intent(context, WorkoutForegroundService::class.java)
                .setAction(WorkoutForegroundService.ACTION_FINISH)
                .putExtra(WorkoutForegroundService.EXTRA_RESULT_RECEIVER, receiver)
            assertNotNull("The app-visible command should start the private service", context.startService(intent))
            assertTrue("The service should respond to finish", responseLatch.await(10, TimeUnit.SECONDS))
            assertEquals(
                WorkoutForegroundService.STATUS_NO_ACTIVE_WORKOUT,
                response.get()?.getString(WorkoutForegroundService.RESULT_STATUS)
            )
        } finally {
            activity.close()
        }
    }

    @Test
    @Suppress("DEPRECATION")
    fun manifestDeclaresOnlyTheRequiredForegroundLocationPermissions() {
        val packageManager = context.packageManager
        val requestedPermissions = packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        ).requestedPermissions.orEmpty().toSet()
        val serviceInfo = packageManager.getServiceInfo(
            ComponentName(context, WorkoutForegroundService::class.java),
            PackageManager.GET_META_DATA
        )

        assertTrue(requestedPermissions.contains("android.permission.ACCESS_FINE_LOCATION"))
        assertTrue(requestedPermissions.contains("android.permission.ACCESS_COARSE_LOCATION"))
        assertTrue(requestedPermissions.contains("android.permission.FOREGROUND_SERVICE"))
        assertTrue(requestedPermissions.contains("android.permission.FOREGROUND_SERVICE_LOCATION"))
        assertTrue(requestedPermissions.contains("android.permission.POST_NOTIFICATIONS"))
        assertFalse(requestedPermissions.contains("android.permission.ACCESS_BACKGROUND_LOCATION"))
        assertFalse(serviceInfo.exported)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION, serviceInfo.foregroundServiceType)
        }
    }
}
