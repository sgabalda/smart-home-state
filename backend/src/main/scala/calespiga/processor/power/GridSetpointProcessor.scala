package calespiga.processor.power

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.Event.System.StartupEvent
import calespiga.model.State
import calespiga.processor.SingleProcessor
import com.softwaremill.quicklens.*
import java.time.Instant

private[power] object GridSetpointProcessor {

  private final case class Impl(item: String) extends SingleProcessor {

    override def process(
        state: State,
        eventData: Event.EventData,
        timestamp: Instant
    ): (State, Set[Action]) = eventData match
      case StartupEvent =>
        (
          state.modify(_.powerManagement.gridSetpoint).setTo(None),
          Set(Action.SetUIItemValue(item, "-"))
        )
      case Event.Victron.GridSetpointReported(value) if value.isFinite =>
        (
          state.modify(_.powerManagement.gridSetpoint).setTo(Some(value)),
          Set(Action.SetUIItemValue(item, f"$value%.0f"))
        )
      case _ =>
        (state, Set.empty)
  }

  def apply(item: String): SingleProcessor = Impl(item)
}
