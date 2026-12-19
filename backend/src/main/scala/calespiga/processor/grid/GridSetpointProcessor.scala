package calespiga.processor.grid

import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.Event.System.StartupEvent
import calespiga.model.State
import calespiga.processor.SingleProcessor
import com.softwaremill.quicklens.*
import java.time.Instant

private[processor] object GridSetpointProcessor {

  private final case class Impl(item: String) extends SingleProcessor {

    override def process(
        state: State,
        eventData: Event.EventData,
        timestamp: Instant
    ): (State, Set[Action]) = eventData match
      case StartupEvent => {
        val currentSetpoint =
          state.powerManagement.gridSetpoint.filter(_.isFinite)
        val resumeSetpointAction =
          state.powerManagement.gridSetpointGoal
            .filter(_.isFinite)
            .filter(goal => !currentSetpoint.contains(goal))
            .map(goal => Action.SetGridSetpoint(goal, currentSetpoint))
            .toSet
        val newState =
          state.modify(_.powerManagement.gridSetpoint).setTo(None)
        (
          newState,
          Set(Action.SetUIItemValue(item, "-")) ++ resumeSetpointAction
        )
      }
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
