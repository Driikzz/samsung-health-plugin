package com.reactnativesamsunghealth

import android.app.Activity
import android.content.pm.PackageManager
import android.util.Log
import com.facebook.react.bridge.*
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.request.DataTypes
import com.samsung.android.sdk.health.data.request.DataType
import com.samsung.android.sdk.health.data.request.LocalTimeFilter
import com.samsung.android.sdk.health.data.data.entries.ExerciseSession
import java.time.LocalDateTime
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.*

class SamsungHealthModule(reactContext: ReactApplicationContext) : ReactContextBaseJavaModule(reactContext) {

    private var healthDataStore: HealthDataStore? = null

    // SupervisorJob: one failing coroutine doesn't cancel others
    // CoroutineExceptionHandler: catches anything that escapes try/catch (Errors, etc.)
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("SamsungHealth", "Unhandled coroutine exception", throwable)
    }
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob() + exceptionHandler)

    override fun getName(): String = "SamsungHealthModule"

    @ReactMethod
    fun isSamsungHealthInstalled(promise: Promise) {
        try {
            reactApplicationContext.packageManager.getPackageInfo("com.sec.android.app.shealth", 0)
            promise.resolve(true)
        } catch (e: PackageManager.NameNotFoundException) {
            promise.resolve(false)
        } catch (e: Throwable) {
            promise.reject("PACKAGE_CHECK_ERROR", e.message)
        }
    }

    @ReactMethod
    fun initialize(promise: Promise) {
        try {
            healthDataStore = HealthDataService.getStore(reactApplicationContext)
            promise.resolve("Samsung Health Store initialized")
        } catch (e: Throwable) {
            promise.reject("INIT_ERROR", e.message)
        }
    }

    @ReactMethod
    fun requestPermissions(promise: Promise) {
        val store = healthDataStore
        if (store == null) { promise.reject("NO_STORE", "Store not initialized."); return }
        val activity = reactApplicationContext.currentActivity as? Activity
        if (activity == null) { promise.reject("NO_ACTIVITY", "Activity is null."); return }

        val permissions = setOf(
            Permission.of(DataTypes.STEPS, AccessType.READ),
            Permission.of(DataTypes.EXERCISE, AccessType.READ)
        )

        scope.launch {
            try {
                val grantedPermissions = store.requestPermissions(permissions, activity)
                if (grantedPermissions.isNotEmpty()) {
                    promise.resolve("PERMISSION_GRANTED")
                } else {
                    promise.reject("PERMISSION_DENIED", "User denied permissions")
                }
            } catch (e: Throwable) {
                Log.e("SamsungHealth", "Error requesting permissions", e)
                promise.reject("PERM_ERROR", e.message)
            }
        }
    }

    @ReactMethod
    fun checkConnection(promise: Promise) {
        var store = healthDataStore
        if (store == null) {
            try {
                store = HealthDataService.getStore(reactApplicationContext)
                healthDataStore = store
            } catch (e: Throwable) {
                promise.resolve(connectionMap(false, false))
                return
            }
        }

        val stepPerm = Permission.of(DataTypes.STEPS, AccessType.READ)
        val exercisePerm = Permission.of(DataTypes.EXERCISE, AccessType.READ)
        val allPerms = setOf(stepPerm, exercisePerm)

        scope.launch {
            try {
                val granted = store?.getGrantedPermissions(allPerms) ?: emptySet()
                val hasSteps = granted.contains(stepPerm)
                val hasExercise = granted.contains(exercisePerm)
                promise.resolve(connectionMap(hasSteps, hasExercise))
            } catch (e: Throwable) {
                Log.e("SamsungHealth", "checkConnection failed: ${e.message}")
                promise.resolve(connectionMap(false, false))
            }
        }
    }

    @ReactMethod
    fun readStepCount(promise: Promise) {
        val store = healthDataStore ?: run {
            promise.reject("NOT_INITIALIZED", "Call initialize() first")
            return
        }
        scope.launch {
            try {
                val startTime = LocalDateTime.of(LocalDate.now(), LocalTime.MIN)
                val endTime = LocalDateTime.now()
                val request = DataType.StepsType.TOTAL.requestBuilder
                    .setLocalTimeFilter(LocalTimeFilter.of(startTime, endTime))
                    .build()
                val result = store.aggregateData(request)
                val totalSteps = if (result.dataList.isNotEmpty()) result.dataList[0].value ?: 0 else 0
                promise.resolve(totalSteps.toString())
            } catch (e: Throwable) {
                Log.e("SamsungHealth", "readStepCount error", e)
                promise.reject("READ_ERROR", e.message)
            }
        }
    }

    @ReactMethod
    fun readStepHistory(promise: Promise) {
        val store = healthDataStore ?: run {
            promise.reject("NOT_INITIALIZED", "Call initialize() first")
            return
        }
        scope.launch {
            try {
                val historyArray = Arguments.createArray()
                val today = LocalDate.now()

                for (i in 14 downTo 0) {
                    val targetDate = today.minusDays(i.toLong())
                    val startTime = LocalDateTime.of(targetDate, LocalTime.MIN)
                    val endTime = LocalDateTime.of(targetDate, LocalTime.MAX)
                    val request = DataType.StepsType.TOTAL.requestBuilder
                        .setLocalTimeFilter(LocalTimeFilter.of(startTime, endTime))
                        .build()
                    try {
                        val result = store.aggregateData(request)
                        val steps = if (result.dataList.isNotEmpty()) result.dataList[0].value ?: 0 else 0
                        val dayMap = Arguments.createMap()
                        dayMap.putString("date", targetDate.toString())
                        dayMap.putInt("value", steps.toInt())
                        historyArray.pushMap(dayMap)
                    } catch (innerEx: Throwable) {
                        Log.e("SamsungHealth", "Error reading day $targetDate: ${innerEx.message}")
                    }
                }
                promise.resolve(historyArray)
            } catch (e: Throwable) {
                Log.e("SamsungHealth", "readStepHistory error", e)
                promise.reject("READ_ERROR", e.message)
            }
        }
    }

    @ReactMethod
    fun readExercises(promise: Promise) {
        val store = healthDataStore ?: run {
            promise.reject("NOT_INITIALIZED", "Call initialize() first")
            return
        }
        scope.launch {
            try {
                val startTime = LocalDateTime.of(LocalDate.now().minusWeeks(3), LocalTime.MIN)
                val endTime = LocalDateTime.now()
                val request = DataTypes.EXERCISE.readDataRequestBuilder
                    .setLocalTimeFilter(LocalTimeFilter.of(startTime, endTime))
                    .build()

                val result = store.readData(request)
                val exercisesArray = Arguments.createArray()

                result.dataList.forEach { dataPoint ->
                    val map = Arguments.createMap()
                    map.putString("startTime", dataPoint.startTime.toString())
                    map.putString("endTime", dataPoint.endTime.toString())

                    try {
                        val typeObj = dataPoint.getValue(DataType.ExerciseType.EXERCISE_TYPE)
                        map.putString("type", typeObj?.toString() ?: "Unknown")
                    } catch (e: Throwable) {
                        map.putString("type", "Unknown")
                    }

                    try {
                        val sessions = dataPoint.getValue(DataType.ExerciseType.SESSIONS) as? List<ExerciseSession>
                        if (sessions != null && sessions.isNotEmpty()) {
                            val session = sessions[0]
                            map.putString("distance", (session.distance ?: 0.0f).toString())
                            try {
                                map.putString("duration", session.duration.toMillis().toString())
                            } catch (e: Throwable) {
                                map.putString("duration", session.duration.toString())
                            }
                        } else {
                            map.putString("distance", "0")
                            map.putString("duration", "0")
                        }
                    } catch (e: Throwable) {
                        Log.e("SamsungHealth", "Error reading session: ${e.message}")
                        map.putString("distance", "0")
                        map.putString("duration", "0")
                    }

                    exercisesArray.pushMap(map)
                }
                promise.resolve(exercisesArray)
            } catch (e: Throwable) {
                Log.e("SamsungHealth", "readExercises error", e)
                promise.reject("READ_ERROR", e.message)
            }
        }
    }

    private fun connectionMap(steps: Boolean, exercise: Boolean): WritableMap {
        return Arguments.createMap().apply {
            putBoolean("steps", steps)
            putBoolean("exercise", exercise)
            putBoolean("connected", steps || exercise)
        }
    }
}
