package com.prem.tejas.data.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import com.prem.tejas.domain.model.AndroidSystemInfo
import com.prem.tejas.domain.model.CpuProcessorInfo
import com.prem.tejas.domain.model.DeviceIdentityInfo
import com.prem.tejas.domain.model.DisplayMetricsInfo
import com.prem.tejas.domain.model.GpuGraphicsInfo
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.model.SensorSummaryInfo
import com.prem.tejas.domain.model.ThermalStatusInfo
import com.prem.tejas.domain.model.ThermalStatusLevel
import com.prem.tejas.domain.model.UptimeBootInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class AndroidHardwareDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    @Volatile
    private var cachedGpuInfo: GpuGraphicsInfo? = null

    fun readSnapshot(): HardwareSnapshot {
        val device = readDeviceIdentity()
        val system = readAndroidSystem()
        val cpu = readCpuProcessor()
        val gpu = cachedGpuInfo ?: readGpuInfoSafely().also { cachedGpuInfo = it }
        val display = readDisplayMetrics()
        val sensors = readSensors()
        val thermal = readThermalStatus()
        val uptime = readUptimeBoot()

        return HardwareSnapshot(
            device = device,
            system = system,
            cpu = cpu,
            gpu = gpu,
            display = display,
            sensors = sensors,
            thermal = thermal,
            uptime = uptime,
            refreshedAtMillis = System.currentTimeMillis()
        )
    }

    private fun readDeviceIdentity(): DeviceIdentityInfo = DeviceIdentityInfo(
        manufacturer = HardwareMapper.sanitizeField(Build.MANUFACTURER),
        model = HardwareMapper.sanitizeField(Build.MODEL),
        deviceName = HardwareMapper.sanitizeField(Build.DEVICE),
        product = HardwareMapper.sanitizeField(Build.PRODUCT),
        brand = HardwareMapper.sanitizeField(Build.BRAND),
        hardware = HardwareMapper.sanitizeField(Build.HARDWARE),
        board = HardwareMapper.sanitizeField(Build.BOARD)
    )

    private fun readAndroidSystem(): AndroidSystemInfo {
        val kernel = HardwareMapper.sanitizeField(System.getProperty("os.version"))
            ?: readFileSafely("/proc/version")?.lineSequence()?.firstOrNull()?.take(120)
        return AndroidSystemInfo(
            androidVersion = HardwareMapper.sanitizeField(Build.VERSION.RELEASE),
            apiLevel = Build.VERSION.SDK_INT,
            codename = HardwareMapper.sanitizeField(Build.VERSION.CODENAME),
            buildId = HardwareMapper.sanitizeField(Build.DISPLAY) ?: HardwareMapper.sanitizeField(Build.ID),
            securityPatch = HardwareMapper.sanitizeField(Build.VERSION.SECURITY_PATCH),
            kernelVersion = kernel,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            osArch = HardwareMapper.sanitizeField(System.getProperty("os.arch")),
            fingerprint = HardwareMapper.sanitizeField(Build.FINGERPRINT)
        )
    }

    private fun readCpuProcessor(): CpuProcessorInfo {
        val socMfg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            HardwareMapper.sanitizeField(Build.SOC_MANUFACTURER)
        } else {
            null
        }
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            HardwareMapper.sanitizeField(Build.SOC_MODEL)
        } else {
            null
        }
        val cpuInfoText = readFileSafely("/proc/cpuinfo")
        val processorName = HardwareMapper.parseCpuInfoProcessor(cpuInfoText)

        return CpuProcessorInfo(
            socManufacturer = socMfg,
            socModel = socModel,
            processorName = processorName,
            architecture = HardwareMapper.sanitizeField(System.getProperty("os.arch")),
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
            hardware = HardwareMapper.sanitizeField(Build.HARDWARE),
            board = HardwareMapper.sanitizeField(Build.BOARD)
        )
    }

    private fun readGpuInfoSafely(): GpuGraphicsInfo = runCatching {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) {
            return GpuGraphicsInfo(null, null, null, emptyList())
        }
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            return GpuGraphicsInfo(null, null, null, emptyList())
        }
        try {
            val attribList = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attribList, 0, configs, 0, 1, numConfigs, 0) ||
                numConfigs[0] <= 0 || configs[0] == null
            ) {
                return GpuGraphicsInfo(null, null, null, emptyList())
            }
            val config = configs[0]!!
            val pbufferAttribs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE
            )
            val surface = EGL14.eglCreatePbufferSurface(display, config, pbufferAttribs, 0)
            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            val eglContext = EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                contextAttribs,
                0
            )
            if (surface == EGL14.EGL_NO_SURFACE || eglContext == EGL14.EGL_NO_CONTEXT) {
                if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
                if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext)
                return GpuGraphicsInfo(null, null, null, emptyList())
            }
            try {
                if (!EGL14.eglMakeCurrent(display, surface, surface, eglContext)) {
                    return GpuGraphicsInfo(null, null, null, emptyList())
                }
                val renderer = HardwareMapper.sanitizeField(GLES20.glGetString(GLES20.GL_RENDERER))
                val vendor = HardwareMapper.sanitizeField(GLES20.glGetString(GLES20.GL_VENDOR))
                val glVersion = HardwareMapper.sanitizeField(GLES20.glGetString(GLES20.GL_VERSION))
                val extensions = GLES20.glGetString(GLES20.GL_EXTENSIONS)
                    ?.split(' ')
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    ?: emptyList()
                return GpuGraphicsInfo(
                    renderer = renderer,
                    vendor = vendor,
                    glEsVersion = glVersion,
                    glEsExtensions = extensions
                )
            } finally {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                EGL14.eglDestroySurface(display, surface)
                EGL14.eglDestroyContext(display, eglContext)
            }
        } finally {
            EGL14.eglTerminate(display)
        }
    }.getOrDefault(GpuGraphicsInfo(null, null, null, emptyList()))

    private fun readDisplayMetrics(): DisplayMetricsInfo {
        val dm = context.resources.displayMetrics
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val primaryDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)

        val activeMode = primaryDisplay?.mode
        val supportedModes = primaryDisplay?.supportedModes
            ?.map { "${it.physicalWidth}×${it.physicalHeight} @ ${it.refreshRate.roundToInt()} Hz" }
            ?.distinct()
            ?: emptyList()

        val physicalWidth = activeMode?.physicalWidth ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds?.width()
            }.getOrNull()
        } else {
            null
        }
        val physicalHeight = activeMode?.physicalHeight ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds?.height()
            }.getOrNull()
        } else {
            null
        }

        val refreshRate = activeMode?.refreshRate ?: primaryDisplay?.refreshRate
        val rotationDegrees = HardwareMapper.mapRotationDegrees(primaryDisplay?.rotation)
        val currentModeSummary = if (activeMode != null) {
            "${activeMode.physicalWidth}×${activeMode.physicalHeight} @ ${activeMode.refreshRate.roundToInt()} Hz"
        } else {
            null
        }

        return DisplayMetricsInfo(
            physicalWidthPx = physicalWidth,
            physicalHeightPx = physicalHeight,
            logicalWidthPx = dm.widthPixels.takeIf { it > 0 },
            logicalHeightPx = dm.heightPixels.takeIf { it > 0 },
            density = dm.density.takeIf { it > 0f },
            densityDpi = dm.densityDpi.takeIf { it > 0 },
            refreshRateHz = refreshRate?.takeIf { it > 0f },
            rotationDegrees = rotationDegrees,
            currentModeSummary = currentModeSummary,
            supportedModes = supportedModes
        )
    }

    private fun readSensors(): List<SensorSummaryInfo> {
        val sensorManager = context.getSystemService(SensorManager::class.java) ?: return emptyList()
        return runCatching {
            sensorManager.getSensorList(Sensor.TYPE_ALL).map { sensor ->
                SensorSummaryInfo(
                    name = sensor.name.orEmpty().ifBlank { "Unnamed Sensor" },
                    typeName = HardwareMapper.mapSensorTypeName(sensor.type),
                    vendor = sensor.vendor.orEmpty().ifBlank { "Unknown" },
                    version = sensor.version,
                    maxRange = sensor.maximumRange,
                    resolution = sensor.resolution,
                    powerMa = sensor.power,
                    isWakeUp = sensor.isWakeUpSensor,
                    isDynamic = sensor.isDynamicSensor
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun readThermalStatus(): ThermalStatusInfo {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ThermalStatusInfo(
                status = ThermalStatusLevel.UNAVAILABLE,
                isWarning = false,
                isApiSupported = false,
                sourceNote = "Thermal status API requires Android 10 (API 29+)"
            )
        }
        val pm = context.getSystemService(PowerManager::class.java)
        val rawStatus = runCatching { pm?.currentThermalStatus }.getOrNull()
        val level = HardwareMapper.mapThermalStatus(rawStatus)
        return ThermalStatusInfo(
            status = level,
            isWarning = HardwareMapper.isThermalWarning(level),
            isApiSupported = true,
            sourceNote = "PowerManager.currentThermalStatus (does not expose raw CPU/battery temperatures)"
        )
    }

    private fun readUptimeBoot(): UptimeBootInfo {
        val now = System.currentTimeMillis()
        val uptime = SystemClock.uptimeMillis().coerceAtLeast(0L)
        val elapsed = SystemClock.elapsedRealtime().coerceAtLeast(0L)
        val estimatedBoot = (now - elapsed).coerceAtLeast(0L)
        return UptimeBootInfo(
            uptimeMillis = uptime,
            elapsedRealtimeMillis = elapsed,
            estimatedBootTimeMillis = estimatedBoot,
            isLongRunning = HardwareMapper.isLongRunningDevice(elapsed)
        )
    }

    private fun readFileSafely(path: String): String? = runCatching {
        val file = File(path)
        if (file.exists() && file.canRead()) file.readText() else null
    }.getOrNull()

    fun observeHardwareChanges(): Flow<HardwareSnapshot> = callbackFlow {
        trySend(readSnapshot())

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            awaitClose { }
            return@callbackFlow
        }

        val pm = context.getSystemService(PowerManager::class.java)
        if (pm == null) {
            awaitClose { }
            return@callbackFlow
        }

        val listener = PowerManager.OnThermalStatusChangedListener {
            trySend(readSnapshot())
        }

        val registered = runCatching {
            pm.addThermalStatusListener(listener)
        }.isSuccess

        awaitClose {
            if (registered) {
                runCatching { pm.removeThermalStatusListener(listener) }
            }
        }
    }
}

