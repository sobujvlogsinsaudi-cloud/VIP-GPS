package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal object DemoFleetProvider {

    fun buildDemoVehicles(nowMillis: Long = System.currentTimeMillis()): List<FleetVehicle> {
        val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val nowLabel = timeFmt.format(Date(nowMillis))
        val idleTime = timeFmt.format(Date(nowMillis - 12 * 60_000L))
        val stopTime = timeFmt.format(Date(nowMillis - 75 * 60_000L))
        val offlineTime = timeFmt.format(Date(nowMillis - 6 * 3_600_000L))

        return listOf(
            FleetVehicle(
                id = -1001L,
                name = "DEMO-01 (Dhaka Car)",
                imei = "860011002200101",
                plateNumber = "DM-GA-19-4821",
                status = VehicleMotionStatus.Moving,
                speedKmh = 46,
                latitude = 23.7937,
                longitude = 90.4066,
                courseDegrees = 48f,
                address = "Banani Road 11, Dhaka",
                stopDuration = "0m",
                ignitionOn = true,
                todayMileageKm = 68.4,
                totalKm = 18420.0,
                expirationDate = "2027-12-31",
                lastTime = nowLabel,
                serverTime = nowLabel,
                simNumber = "01700000101",
                onlineStatus = "online",
                isActive = true,
                isExpired = false,
                groupName = "Demo Fleet",
                iconTypeKey = VehicleIconType.Car.key,
                carBatteryLabel = "13.9V",
                deviceBatteryPercent = "98%"
            ),
            FleetVehicle(
                id = -1002L,
                name = "DEMO-02 (Uttara SUV)",
                imei = "860011002200102",
                plateNumber = "DM-GHA-14-7305",
                status = VehicleMotionStatus.Moving,
                speedKmh = 34,
                latitude = 23.8682,
                longitude = 90.3910,
                courseDegrees = 165f,
                address = "Uttara Sector 7, Dhaka",
                stopDuration = "0m",
                ignitionOn = true,
                todayMileageKm = 51.2,
                totalKm = 24190.0,
                expirationDate = "2027-08-15",
                lastTime = nowLabel,
                serverTime = nowLabel,
                simNumber = "01700000102",
                onlineStatus = "online",
                isActive = true,
                isExpired = false,
                groupName = "Demo Fleet",
                iconTypeKey = VehicleIconType.SUV.key,
                carBatteryLabel = "14.1V",
                deviceBatteryPercent = "94%"
            ),
            FleetVehicle(
                id = -1003L,
                name = "DEMO-03 (Gulshan Pickup)",
                imei = "860011002200103",
                plateNumber = "DM-DA-11-3092",
                status = VehicleMotionStatus.Idle,
                speedKmh = 0,
                latitude = 23.7809,
                longitude = 90.4161,
                courseDegrees = 90f,
                address = "Gulshan-1 Circle, Dhaka",
                stopDuration = "12m",
                ignitionOn = true,
                todayMileageKm = 29.8,
                totalKm = 41200.0,
                expirationDate = "2027-06-20",
                lastTime = idleTime,
                serverTime = nowLabel,
                simNumber = "01700000103",
                onlineStatus = "ack",
                isActive = true,
                isExpired = false,
                groupName = "Demo Fleet",
                iconTypeKey = VehicleIconType.Pickup.key,
                carBatteryLabel = "12.8V",
                deviceBatteryPercent = "88%"
            ),
            FleetVehicle(
                id = -1004L,
                name = "DEMO-04 (Motijheel Truck)",
                imei = "860011002200104",
                plateNumber = "DM-TA-18-5510",
                status = VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.7330,
                longitude = 90.4172,
                courseDegrees = 0f,
                address = "Motijheel Commercial Area, Dhaka",
                stopDuration = "1h 15m",
                ignitionOn = false,
                todayMileageKm = 14.5,
                totalKm = 95400.0,
                expirationDate = "2026-12-28",
                lastTime = stopTime,
                serverTime = nowLabel,
                simNumber = "01700000104",
                onlineStatus = "ack",
                isActive = true,
                isExpired = false,
                groupName = "Demo Fleet",
                iconTypeKey = VehicleIconType.Truck.key,
                carBatteryLabel = "24.2V",
                deviceBatteryPercent = "91%"
            ),
            FleetVehicle(
                id = -1005L,
                name = "DEMO-05 (Mirpur Microbus)",
                imei = "860011002200105",
                plateNumber = "DM-CHA-51-2180",
                status = VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.8069,
                longitude = 90.3687,
                courseDegrees = 270f,
                address = "Mirpur-10 Circle, Dhaka",
                stopDuration = "6h",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 63110.0,
                expirationDate = "2027-03-10",
                lastTime = offlineTime,
                serverTime = nowLabel,
                simNumber = "01700000105",
                onlineStatus = "offline",
                isActive = true,
                isExpired = false,
                groupName = "Demo Fleet",
                iconTypeKey = VehicleIconType.Microbus.key,
                carBatteryLabel = "12.4V",
                deviceBatteryPercent = "76%"
            ),
            FleetVehicle(
                id = -1006L,
                name = "DEMO-06 (Dhanmondi Sedan)",
                imei = "860011002200106",
                plateNumber = "DM-GA-22-9044",
                status = VehicleMotionStatus.Stopped,
                speedKmh = 0,
                latitude = 23.7465,
                longitude = 90.3760,
                courseDegrees = 180f,
                address = "Dhanmondi 27, Dhaka",
                stopDuration = "2d",
                ignitionOn = false,
                todayMileageKm = 0.0,
                totalKm = 32800.0,
                expirationDate = "2025-11-30",
                lastTime = offlineTime,
                serverTime = nowLabel,
                simNumber = "01700000106",
                onlineStatus = "offline",
                isActive = true,
                isExpired = true,
                groupName = "Demo Fleet",
                iconTypeKey = VehicleIconType.Car.key,
                carBatteryLabel = "12.1V",
                deviceBatteryPercent = "65%"
            )
        )
    }

    fun advanceDemoVehicles(
        current: List<FleetVehicle>,
        tick: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): List<FleetVehicle> {
        val nowLabel = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(nowMillis))
        val angle1 = (tick % 360) * (Math.PI / 60.0)
        val angle2 = ((tick + 90) % 360) * (Math.PI / 72.0)

        return current.map { v ->
            when (v.id) {
                -1001L -> {
                    val lat = 23.7937 + 0.0028 * sin(angle1)
                    val lng = 90.4066 + 0.0032 * cos(angle1)
                    val heading = (((Math.toDegrees(angle1) + 90.0) % 360.0 + 360.0) % 360.0).toFloat()
                    val speed = 42 + ((tick * 3) % 15)
                    v.copy(
                        latitude = lat,
                        longitude = lng,
                        courseDegrees = heading,
                        speedKmh = speed,
                        todayMileageKm = ((v.todayMileageKm ?: 68.4) + 0.012),
                        lastTime = nowLabel,
                        serverTime = nowLabel
                    )
                }
                -1002L -> {
                    val lat = 23.8682 + 0.0024 * cos(angle2)
                    val lng = 90.3910 + 0.0026 * sin(angle2)
                    val heading = (((Math.toDegrees(angle2) + 180.0) % 360.0 + 360.0) % 360.0).toFloat()
                    val speed = 31 + ((tick * 2) % 13)
                    v.copy(
                        latitude = lat,
                        longitude = lng,
                        courseDegrees = heading,
                        speedKmh = speed,
                        todayMileageKm = ((v.todayMileageKm ?: 51.2) + 0.009),
                        lastTime = nowLabel,
                        serverTime = nowLabel
                    )
                }
                else -> v
            }
        }
    }

    fun buildDemoAlerts(nowMillis: Long = System.currentTimeMillis()): List<FleetAlert> {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return listOf(
            FleetAlert(
                id = "demo_alert_1",
                deviceName = "DEMO-01 (Dhaka Car)",
                message = "Ignition On • Speed 46 km/h",
                time = fmt.format(Date(nowMillis - 4 * 60_000L)),
                address = "Banani Road 11, Dhaka",
                type = "ignition_on",
                deviceId = -1001L,
                latitude = 23.7937,
                longitude = 90.4066,
                speedKmh = 46
            ),
            FleetAlert(
                id = "demo_alert_2",
                deviceName = "DEMO-02 (Uttara SUV)",
                message = "Entered Geofence: Uttara Hub",
                time = fmt.format(Date(nowMillis - 18 * 60_000L)),
                address = "Uttara Sector 7, Dhaka",
                type = "zone_in",
                deviceId = -1002L,
                latitude = 23.8682,
                longitude = 90.3910,
                speedKmh = 34
            ),
            FleetAlert(
                id = "demo_alert_3",
                deviceName = "DEMO-03 (Gulshan Pickup)",
                message = "Engine Idle for 10+ minutes",
                time = fmt.format(Date(nowMillis - 35 * 60_000L)),
                address = "Gulshan-1 Circle, Dhaka",
                type = "idle",
                deviceId = -1003L,
                latitude = 23.7809,
                longitude = 90.4161,
                speedKmh = 0
            ),
            FleetAlert(
                id = "demo_alert_4",
                deviceName = "DEMO-04 (Motijheel Truck)",
                message = "Ignition Off • Parked safely",
                time = fmt.format(Date(nowMillis - 75 * 60_000L)),
                address = "Motijheel Commercial Area, Dhaka",
                type = "ignition_off",
                deviceId = -1004L,
                latitude = 23.7330,
                longitude = 90.4172,
                speedKmh = 0
            )
        )
    }

    fun buildDemoGeofences(): List<FleetGeofence> = listOf(
        FleetGeofence(
            id = -2001L,
            name = "Banani Hub (Demo)",
            active = true,
            colorHex = "#1B9E4B",
            centerLat = 23.7937,
            centerLng = 90.4066,
            type = "circle",
            radiusMeters = 450.0
        ),
        FleetGeofence(
            id = -2002L,
            name = "Uttara Depot (Demo)",
            active = true,
            colorHex = "#1B6EF3",
            centerLat = 23.8682,
            centerLng = 90.3910,
            type = "circle",
            radiusMeters = 600.0
        )
    )

    fun buildDemoServerAlertRules(vehicles: List<FleetVehicle>): List<ServerAlertRule> {
        val ids = vehicles.map { it.id }
        return listOf(
            ServerAlertRule(
                id = -3001L,
                name = "Overspeed Alert (>80 km/h)",
                type = "overspeed",
                active = true,
                deviceIds = ids,
                deviceCount = ids.size,
                overspeedSpeedKmh = 80
            ),
            ServerAlertRule(
                id = -3002L,
                name = "Ignition On/Off Alert",
                type = "ignition",
                active = true,
                deviceIds = ids,
                deviceCount = ids.size
            ),
            ServerAlertRule(
                id = -3003L,
                name = "Banani Hub Entry/Exit",
                type = "geofence_inout",
                active = true,
                deviceIds = ids.take(3),
                deviceCount = ids.take(3).size
            )
        )
    }

    fun buildDemoWeeklyMileage(
        vehicles: List<FleetVehicle>,
        selectedVehicleId: Long?
    ): List<DailyFleetMileage> {
        val todayTotal = if (selectedVehicleId != null && selectedVehicleId != -1L) {
            vehicles.firstOrNull { it.id == selectedVehicleId }?.todayMileageKm ?: 0.0
        } else {
            vehicles.sumOf { it.todayMileageKm ?: 0.0 }
        }
        val baseFactors = listOf(0.72, 0.88, 0.65, 0.94, 0.81, 0.76, 1.0)
        val cal = Calendar.getInstance()
        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val anchorKm = todayTotal.coerceAtLeast(18.0)

        return (-6..0).mapIndexed { index, offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            val km = if (offset == 0) {
                todayTotal
            } else {
                ((anchorKm * baseFactors[index]) * 10.0).roundToInt() / 10.0
            }
            DailyFleetMileage(
                dateIso = isoFmt.format(c.time),
                dayLabel = dayFmt.format(c.time),
                totalKm = km,
                isToday = offset == 0
            )
        }
    }

    fun buildDemoPlaybackSummary(
        vehicle: FleetVehicle,
        fromDate: String,
        toDate: String
    ): VehiclePlaybackSummary {
        val baseLat = vehicle.latitude.takeIf { it != 0.0 } ?: 23.7937
        val baseLng = vehicle.longitude.takeIf { it != 0.0 } ?: 90.4066
        val datePrefix = fromDate.ifBlank {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dates = mutableListOf<String>()
        if (fromDate.isNotBlank() && toDate.isNotBlank() && fromDate != toDate) {
            val startCal = runCatching {
                Calendar.getInstance().apply { time = dayFmt.parse(fromDate) ?: Date() }
            }.getOrNull()
            val endObj = runCatching { dayFmt.parse(toDate) }.getOrNull()
            if (startCal != null && endObj != null) {
                var guard = 0
                while (!startCal.time.after(endObj) && guard < 14) {
                    dates.add(dayFmt.format(startCal.time))
                    startCal.add(Calendar.DAY_OF_YEAR, 1)
                    guard++
                }
            }
        }
        if (dates.isEmpty()) {
            dates.add(datePrefix)
        }

        if (dates.size == 1) {
            val points = listOf(
                PlaybackPoint(baseLat - 0.012, baseLng - 0.010, 0, "$datePrefix 08:15:00", engineOn = false),
                PlaybackPoint(baseLat - 0.011, baseLng - 0.008, 28, "$datePrefix 08:20:00", engineOn = true),
                PlaybackPoint(baseLat - 0.007, baseLng - 0.005, 45, "$datePrefix 08:32:00", engineOn = true),
                PlaybackPoint(baseLat - 0.003, baseLng - 0.002, 54, "$datePrefix 08:44:00", engineOn = true),
                PlaybackPoint(baseLat - 0.003, baseLng - 0.002, 0, "$datePrefix 08:50:00", engineOn = true),
                PlaybackPoint(baseLat - 0.003, baseLng - 0.002, 0, "$datePrefix 09:05:00", engineOn = false),
                PlaybackPoint(baseLat - 0.001, baseLng + 0.001, 38, "$datePrefix 09:18:00", engineOn = true),
                PlaybackPoint(baseLat, baseLng, vehicle.speedKmh.coerceAtLeast(32), "$datePrefix 09:36:00", engineOn = true)
            )
            val distanceKm = (vehicle.todayMileageKm ?: 24.5).coerceAtLeast(12.4)
            val segments = listOf(
                PlaybackTripSegment(
                    distanceKm = (distanceKm * 0.55 * 10.0).roundToInt() / 10.0,
                    maxSpeedKmh = 54,
                    startTime = "08:20 AM",
                    endTime = "08:50 AM",
                    durationLabel = "30m",
                    startIndex = 1,
                    endIndex = 4
                ),
                PlaybackStopSegment(
                    stopNumber = 1,
                    latitude = baseLat - 0.003,
                    longitude = baseLng - 0.002,
                    startTime = "08:50 AM",
                    endTime = "09:15 AM",
                    durationLabel = "25m",
                    engineOnLabel = "5m",
                    startIndex = 4,
                    endIndex = 6
                ),
                PlaybackTripSegment(
                    distanceKm = (distanceKm * 0.45 * 10.0).roundToInt() / 10.0,
                    maxSpeedKmh = vehicle.speedKmh.coerceAtLeast(42),
                    startTime = "09:15 AM",
                    endTime = "09:36 AM",
                    durationLabel = "21m",
                    startIndex = 6,
                    endIndex = 7
                )
            )
            return VehiclePlaybackSummary(
                deviceId = vehicle.id,
                deviceName = vehicle.name,
                distanceLabel = String.format(Locale.US, "%.1f km", distanceKm),
                topSpeedKmh = 54.coerceAtLeast(vehicle.speedKmh),
                moveDuration = "51m",
                stopDuration = "25m",
                idleDuration = "5m",
                points = points,
                segments = segments
            )
        }

        val allPoints = mutableListOf<PlaybackPoint>()
        val allSegments = mutableListOf<PlaybackTimelineSegment>()
        var stopCounter = 0
        var totalKm = 0.0
        var totalMoveMin = 0
        var totalStopMin = 0
        val baseKmPerDay = (vehicle.todayMileageKm ?: 24.5).coerceAtLeast(14.0)

        dates.forEachIndexed { dayIdx, iso ->
            val tripCountForDay = when (dayIdx % 3) {
                0 -> 2
                1 -> 3
                else -> 1
            }
            val dayFactor = 0.7 + ((dayIdx % 4) * 0.14)
            val dayKm = baseKmPerDay * dayFactor
            totalKm += dayKm
            val perTripKm = dayKm / tripCountForDay
            val tripHours = listOf(8, 12, 17)
            for (t in 0 until tripCountForDay) {
                val h = tripHours[t % tripHours.size]
                val startIdx = allPoints.size
                allPoints.add(PlaybackPoint(baseLat - 0.010, baseLng - 0.008, 0, String.format(Locale.US, "%s %02d:05:00", iso, h), engineOn = false))
                allPoints.add(PlaybackPoint(baseLat - 0.008, baseLng - 0.006, 32 + t * 5, String.format(Locale.US, "%s %02d:10:00", iso, h), engineOn = true))
                allPoints.add(PlaybackPoint(baseLat - 0.003, baseLng - 0.002, 48 + t * 6, String.format(Locale.US, "%s %02d:26:00", iso, h), engineOn = true))
                allPoints.add(PlaybackPoint(baseLat, baseLng, 0, String.format(Locale.US, "%s %02d:40:00", iso, h), engineOn = false))
                val endIdx = allPoints.size - 1
                totalMoveMin += 30
                totalStopMin += 15
                stopCounter++
                allSegments.add(
                    PlaybackTripSegment(
                        distanceKm = (perTripKm * 100.0).roundToInt() / 100.0,
                        maxSpeedKmh = (48 + t * 6).coerceAtLeast(vehicle.speedKmh),
                        startTime = String.format(Locale.US, "%02d:10", h),
                        endTime = String.format(Locale.US, "%02d:40", h),
                        durationLabel = "30m",
                        startIndex = startIdx + 1,
                        endIndex = endIdx
                    )
                )
                allSegments.add(
                    PlaybackStopSegment(
                        stopNumber = stopCounter,
                        latitude = baseLat,
                        longitude = baseLng,
                        startTime = String.format(Locale.US, "%02d:40", h),
                        endTime = String.format(Locale.US, "%02d:55", h),
                        durationLabel = "15m",
                        engineOnLabel = if (t == 0) "4m" else null,
                        startIndex = endIdx,
                        endIndex = endIdx
                    )
                )
            }
        }
        return VehiclePlaybackSummary(
            deviceId = vehicle.id,
            deviceName = vehicle.name,
            distanceLabel = String.format(Locale.US, "%.1f km", totalKm),
            topSpeedKmh = 60.coerceAtLeast(vehicle.speedKmh),
            moveDuration = "${totalMoveMin / 60}h ${totalMoveMin % 60}m",
            stopDuration = "${totalStopMin / 60}h ${totalStopMin % 60}m",
            idleDuration = "${dates.size * 4}m",
            points = allPoints,
            segments = allSegments
        )
    }
}
