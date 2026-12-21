package calespiga.shared

final case class SystemStatus(energy: SystemStatus.Energy)

object SystemStatus {
  final case class Energy(
      solarWatts: Double,
      solarDiscardedWatts: Double,
      gridWatts: Double
  )
}
