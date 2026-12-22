package calespiga.shared

final case class SystemStatus(
    energy: SystemStatus.Energy,
    temperatures: SystemStatus.Temperatures
)

object SystemStatus {
  final case class Energy(
      solarWatts: Double,
      solarDiscardedWatts: Double,
      gridWatts: Double,
      homeConsumptionWatts: Double,
      batteryWatts: Double,
      batterySoc: Double
  )

  final case class Temperatures(
      batteryCelsius: Double,
      outdoorCelsius: Double = 0.0,
      batteriesClosetCelsius: Double = 0.0,
      electronicsClosetCelsius: Double = 0.0,
      waterHeaterCelsius: Double = 0.0,
      batteryFanOn: Boolean = false,
      batteryFanSynchronized: Boolean = false,
      electronicsFanOn: Boolean = false,
      electronicsFanSynchronized: Boolean = false,
      temperatureControllerOffline: Boolean = false,
      heaterHot: Boolean = false,
      heaterControllerOffline: Boolean = false
  )
}
