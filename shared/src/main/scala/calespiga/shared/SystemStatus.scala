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

  final case class Temperatures(batteryCelsius: Double)
}
