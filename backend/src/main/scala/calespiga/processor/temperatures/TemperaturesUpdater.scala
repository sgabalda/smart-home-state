package calespiga.processor.temperatures

import calespiga.config.TemperaturesItemsConfig
import calespiga.model.Action
import calespiga.model.Event.EventData
import calespiga.model.Event.System.StartupEvent
import calespiga.model.Event.Temperature.*
import calespiga.model.State
import calespiga.processor.SingleProcessor
import com.softwaremill.quicklens.*
import java.time.Instant

private object TemperaturesUpdater {

  val HIGH_TEMPERATURE_NOTIFICATION_ID_SUFFIX = "-high-temp"
  val LOW_TEMPERATURE_NOTIFICATION_ID_SUFFIX = "-low-temp"

  private final case class Impl(config: TemperaturesItemsConfig)
      extends SingleProcessor {

    private def notifyIfThresholdExceeded(
        currentTemp: Double,
        tempIdentifier: String
    ): Set[Action] = {
      if (currentTemp >= config.highTemperatureThreshold) {
        Set(
          Action.SendNotification(
            tempIdentifier + HIGH_TEMPERATURE_NOTIFICATION_ID_SUFFIX,
            s"Atenció: $tempIdentifier temperatura alta: $currentTemp °C",
            Some(config.thresholdNotificationPeriod)
          )
        )
      } else if (currentTemp <= config.lowTemperatureThreshold) {
        Set(
          Action.SendNotification(
            tempIdentifier + LOW_TEMPERATURE_NOTIFICATION_ID_SUFFIX,
            s"Atenció: $tempIdentifier temperatura baixa: $currentTemp °C",
            Some(config.thresholdNotificationPeriod)
          )
        )
      } else {
        Set.empty
      }
    }
    override def process(
        state: State,
        eventData: EventData,
        timestamp: Instant
    ): (State, Set[Action]) = eventData match
      case StartupEvent =>

        (
          state,
          Set(
            Action.SetUIItemValue(
              config.externalTemperatureItem,
              state.temperatures.goalBatteriesClosetTemperature.toString
            )
          )
        )
      case BatteryClosetTemperatureMeasured(celsius) =>
        (
          state
            .modify(_.temperatures.batteriesClosetTemperature)
            .setTo(Some(celsius)),
          Set(
            Action.SetUIItemValue(
              config.batteryClosetTemperatureItem,
              celsius.toString
            )
          )
        )
      case ElectronicsTemperatureMeasured(celsius) =>
        (
          state
            .modify(_.temperatures.electronicsTemperature)
            .setTo(Some(celsius)),
          Set(
            Action.SetUIItemValue(
              config.electronicsTemperatureItem,
              celsius.toString
            )
          ) ++ notifyIfThresholdExceeded(celsius, "Electrònica")
        )
      case ExternalTemperatureMeasured(celsius) =>
        (
          state.modify(_.temperatures.externalTemperature).setTo(Some(celsius)),
          Set(
            Action.SetUIItemValue(
              config.externalTemperatureItem,
              celsius.toString
            )
          )
        )
      case GoalTemperatureChanged(celsius) =>
        (
          state
            .modify(_.temperatures.goalBatteriesClosetTemperature)
            .setTo(celsius),
          Set.empty
        )
      case BatteriesClosetSettingsChanged(goalTemperature, _) =>
        (
          state
            .modify(_.temperatures.goalBatteriesClosetTemperature)
            .setTo(goalTemperature),
          Set(
            Action.SetUIItemValue(
              config.goalTemperatureItem,
              goalTemperature.toString
            )
          )
        )
      case _ =>
        (state, Set.empty)

  }

  def apply(config: TemperaturesItemsConfig): SingleProcessor = Impl(config)
}
