package calespiga.processor.heater

import calespiga.config.OfflineDetectorConfig
import calespiga.model.Event
import calespiga.model.Event.EventData
import calespiga.model.OfflineOnlineSignal
import calespiga.processor.SingleProcessor
import calespiga.processor.utils.OfflineDetector
import com.softwaremill.quicklens.*

private object HeaterOfflineDetector {

  private val eventMatcher: EventData => Boolean = {
    case Event.Heater.HeaterTemperatureMeasured(_) => true
    case Event.Heater.HeaterPowerStatusReported(_) => true
    case Event.System.StartupEvent                 => true
    case _                                         => false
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
        state.modify(_.heater.online).setTo(Some(onlineState))
    )
}
