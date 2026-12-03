package calespiga.processor.power

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.Event.System.StartupEvent
import calespiga.model.State
import calespiga.processor.SingleProcessor
import com.softwaremill.quicklens.*
import java.time.Instant

private[power] object ACOutFrequencyProcessor {

  private final case class Impl(item: String) extends SingleProcessor {

    override def process(
        state: State,
        eventData: Event.EventData,
        timestamp: Instant
    ): (State, Set[Action]) = eventData match
      case StartupEvent =>
        (
          state
            .modify(_.powerManagement.acOutFrequency)
            .setTo(None)
            .modify(_.powerManagement.acOutFrequencyLastUpdate)
            .setTo(None),
          Set(Action.SetUIItemValue(item, "-"))
        )
      case Event.Victron.ACOutFrequencyReported(frequency)
          if frequency.isFinite =>
        (
          state
            .modify(_.powerManagement.acOutFrequency)
            .setTo(Some(frequency))
            .modify(_.powerManagement.acOutFrequencyLastUpdate)
            .setTo(Some(timestamp)),
          Set(Action.SetUIItemValue(item, f"$frequency%.2f"))
        )
      case _ =>
        (state, Set.empty)
  }

  def apply(item: String): SingleProcessor = Impl(item)
}
