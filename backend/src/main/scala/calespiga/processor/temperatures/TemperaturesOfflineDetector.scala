package calespiga.processor.temperatures

import calespiga.config.OfflineDetectorConfig
import calespiga.model.Event
import calespiga.model.OfflineOnlineSignal
import calespiga.processor.SingleProcessor
import calespiga.processor.utils.OfflineDetector
import com.softwaremill.quicklens.*

private object TemperaturesOfflineDetector {

  private def eventMatcher(event: Event.EventData): Boolean = {
    event match {
      case Event.Temperature.ElectronicsTemperatureMeasured(_)   => true
      case Event.Temperature.ExternalTemperatureMeasured(_)      => true
      case Event.Temperature.BatteryClosetTemperatureMeasured(_) => true
      case Event.Temperature.Fans.BatteryFanStatus(_)            => true
      case Event.Temperature.Fans.ElectronicsFanStatus(_)        => true
      case _                                                     => false
    }
  }

  def apply(
      offlineConfig: OfflineDetectorConfig,
      heaterId: String,
      onlineStatusItem: String
  ): SingleProcessor =
    OfflineDetector(
      offlineConfig,
      heaterId,
      eventMatcher,
      onlineStatusItem,
      (state, onlineState: OfflineOnlineSignal) =>
        state.modify(_.temperatures.online).setTo(Some(onlineState))
    )
}
