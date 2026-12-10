package com.prem.tejas.data.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatterySnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidBatteryDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    private val batteryManager: BatteryManager?
        get() = context.getSystemService(BatteryManager::class.java)

    fun readSnapshot(intentOverride: Intent? = null): BatterySnapshot {
        val intent = intentOverride ?: context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val manager = batteryManager

        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)?.takeIf { it >= 0 }
        val rawScale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1)?.takeIf { it > 0 }
        val isPresent = if (intent?.hasExtra(BatteryManager.EXTRA_PRESENT) == true) {
            intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
        } else {
            null
        }

        val statusInt = intent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN
        ) ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val chargingStatus = BatteryMapper.mapChargingStatus(statusInt)

        val pluggedInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val powerSource = BatteryMapper.mapPowerSource(pluggedInt)

        val isCharging = chargingStatus == BatteryChargingStatus.CHARGING ||
            manager?.isCharging == true

        val healthInt = intent?.getIntExtra(
            BatteryManager.EXTRA_HEALTH,
            BatteryManager.BATTERY_HEALTH_UNKNOWN
        ) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
        val healthStatus = BatteryMapper.mapHealthStatus(healthInt)

        val tempTenths = if (intent?.hasExtra(BatteryManager.EXTRA_TEMPERATURE) == true) {
            intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        } else {
            null
        }
        val voltageMv = if (intent?.hasExtra(BatteryManager.EXTRA_VOLTAGE) == true) {
            intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, Int.MIN_VALUE)
        } else {
            null
        }
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        val capacityProp = manager?.let {
            BatteryMapper.sanitizeCapacityProperty(
                it.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            )
        }
        val chargeCounter = manager?.let {
            BatteryMapper.sanitizeLongProperty(
                it.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            )
        }
        val currentNow = manager?.let {
            BatteryMapper.sanitizeLongProperty(
                it.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
                allowNegative = true
            )
        }
        val currentAvg = manager?.let {
            BatteryMapper.sanitizeLongProperty(
                it.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE),
                allowNegative = true
            )
        }
        val energyCounter = manager?.let {
            BatteryMapper.sanitizeLongProperty(
                it.getLongProperty(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)
            )
        }
        val chargeTimeRemaining = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager?.let {
                BatteryMapper.sanitizeLongProperty(it.computeChargeTimeRemaining())
            }
        } else {
            null
        }

        return BatterySnapshot(
            percentage = BatteryMapper.computePercentage(rawLevel, rawScale, capacityProp),
            level = rawLevel,
            scale = rawScale,
            isPresent = isPresent,
            chargingStatus = chargingStatus,
            powerSource = powerSource,
            isCharging = isCharging,
            healthStatus = healthStatus,
            temperatureCelsius = BatteryMapper.convertTemperatureTenthsToCelsius(tempTenths),
            voltageVolts = BatteryMapper.convertMillivoltsToVolts(voltageMv),
            technology = technology,
            chargeCounterMicroAh = chargeCounter,
            currentNowMicroA = currentNow,
            currentAverageMicroA = currentAvg,
            energyCounterNwh = energyCounter,
            capacityPercent = capacityProp,
            chargeTimeRemainingMillis = chargeTimeRemaining,
            refreshedAtMillis = System.currentTimeMillis()
        )
    }

    fun observeBatteryChanges(): Flow<BatterySnapshot> = callbackFlow {
        trySend(readSnapshot())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val overrideIntent = if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                    intent
                } else {
                    null
                }
                trySend(readSnapshot(overrideIntent))
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}

