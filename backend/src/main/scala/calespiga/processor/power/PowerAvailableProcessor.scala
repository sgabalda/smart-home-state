package calespiga.processor.power

import calespiga.config.PowerAvailableProcessorConfig
import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.Event.Power.PowerProductionReadingError
import calespiga.model.Event.System.StartupEvent
import calespiga.model.State
import calespiga.processor.SingleProcessor
import com.softwaremill.quicklens.*
import java.time.Instant
import java.time.ZoneId

object PowerAvailableProcessor {

  val ALERT_READING_ERROR = "power-available-reading-error"
  val ALERT_NO_PRODUCTION_IN_HOURS_ID = "power-available-no-production-hours"

  val STATUS_OK = "OK"
  val STATUS_TEMPORARY_ERROR = "Error temporal..."
  val STATUS_CONTINUOUS_ERROR = "Error continuat"

  private final case class Impl(
      config: PowerAvailableProcessorConfig,
      zoneId: ZoneId
  ) extends SingleProcessor {

    def actionsBasedOnPower(
        powerAvailable: Float
    ): Set[Action] = {
      Set(
        Option.when(powerAvailable > 0) {
          Action.Delayed(
            ALERT_NO_PRODUCTION_IN_HOURS_ID,
            Action.SendNotification(
              ALERT_NO_PRODUCTION_IN_HOURS_ID,
              s"No s'ha rebut cap potència generada en ${config.periodAlarmNoProduction}",
              None
            ),
            config.periodAlarmNoProduction
          )
        }
      ).flatten
    }

    def updateUIItemActions(
        powerAvailable: Float,
        powerProduced: Float,
        powerDiscarded: Float
    ): Set[Action] = {
      Set(
        Action.SetUIItemValue(
          config.powerAvailableItem,
          f"$powerAvailable%.0f"
        ),
        Action.SetUIItemValue(
          config.powerProducedItem,
          f"$powerProduced%.0f"
        ),
        Action.SetUIItemValue(
          config.powerDiscardedItem,
          f"$powerDiscarded%.0f"
        )
      )
    }

    def homeConsumptionUIActions(homeConsumption: Float): Set[Action] =
      Set(
        Action.SetUIItemValue(
          config.homeConsumptionItem,
          f"$homeConsumption%.0f"
        )
      )

    def networkPowerUIActions(powerFromNetwork: Float): Set[Action] =
      Set(
        Action.SetUIItemValue(
          config.powerFromNetworkItem,
          f"$powerFromNetwork%.0f"
        )
      )

    private def calculatePower(
        powerProduced: Float,
        frequency: Float
    ): (Float, Float) =
      if (frequency >= 52f) {
        val powerAvailable = config.maxPowerAvailable
        val powerDiscarded =
          Math.max(0f, powerAvailable - powerProduced)
        (powerAvailable, powerDiscarded)
      } else if (frequency <= 51f) {
        (powerProduced, 0f)
      } else {
        val availablePowerEstimation =
          powerProduced / (52f - frequency)
        val powerAvailable =
          Math.min(availablePowerEstimation, config.maxPowerAvailable)
        val powerDiscarded =
          Math.max(0f, powerAvailable - powerProduced)
        (powerAvailable, powerDiscarded)
      }

    private def updateProduction(
        state: State,
        powerProduced: Float,
        frequency: Float,
        timestamp: Instant
    ): (State, Set[Action]) = {
      val (powerAvailable, powerDiscarded) =
        calculatePower(powerProduced, frequency)
      val newState = state
        .modify(_.powerManagement.acOutFrequency)
        .setTo(Some(frequency))
        .modify(_.powerManagement.production.powerAvailable)
        .setTo(Some(powerAvailable))
        .modify(_.powerManagement.production.powerProduced)
        .setTo(Some(powerProduced))
        .modify(_.powerManagement.production.powerDiscarded)
        .setTo(Some(powerDiscarded))
        .modify(_.powerManagement.production.lastError)
        .setTo(None)
        .modify(_.powerManagement.production.lastUpdate)
        .setTo(Some(timestamp))
        .modify(_.powerManagement.production.lastProducedPower)
        .using(current =>
          if (powerProduced > 0) Some(timestamp)
          else current
        )
      (
        newState,
        updateUIItemActions(
          powerAvailable,
          powerProduced,
          powerDiscarded
        ) ++ actionsBasedOnPower(powerAvailable) +
          Action.SetUIItemValue(config.readingsStatusItem, STATUS_OK)
      )
    }

    private def frequencyIsFresh(
        state: State,
        timestamp: Instant
    ): Boolean = {
      val cutoff =
        timestamp.minusMillis(config.acOutFrequencyMaxAge.toMillis)
      state.powerManagement.acOutFrequencyLastUpdate.exists(
        _.compareTo(cutoff) >= 0
      )
    }

    override def process(
        state: State,
        eventData: Event.EventData,
        timestamp: Instant
    ): (State, Set[Action]) = eventData match

      case StartupEvent =>
        (
          state
            .modify(_.powerManagement.production.powerAvailable)
            .setTo(None)
            .modify(_.powerManagement.production.powerProduced)
            .setTo(None)
            .modify(_.powerManagement.production.powerDiscarded)
            .setTo(None)
            .modify(_.powerManagement.homeConsumption)
            .setTo(None)
            .modify(_.powerManagement.powerFromNetwork)
            .setTo(None)
            .modify(_.powerManagement.acOutFrequency)
            .setTo(None)
            .modify(_.powerManagement.acOutFrequencyLastUpdate)
            .setTo(None)
            .modify(_.powerManagement.production.lastError)
            .setTo(None),
          updateUIItemActions(0f, 0f, 0f) ++
            homeConsumptionUIActions(0f) ++
            networkPowerUIActions(0f) +
            Action.SetUIItemValue(
              config.readingsStatusItem,
              STATUS_OK
            )
        )
      case Event.Victron.HomeConsumptionPower(powerConsumed)
          if powerConsumed.isFinite =>
        (
          state
            .modify(_.powerManagement.homeConsumption)
            .setTo(Some(powerConsumed)),
          homeConsumptionUIActions(powerConsumed)
        )
      case Event.Victron.SunnyBoyProducedPower(powerProduced)
          if powerProduced.isFinite && powerProduced >= 0f =>
        state.powerManagement.acOutFrequency match
          case Some(frequency)
              if frequency.isFinite && frequencyIsFresh(state, timestamp) =>
            updateProduction(state, powerProduced, frequency, timestamp)
          case _ =>
            (state, Set.empty)
      case Event.Victron.ACOutFrequencyReported(frequency)
          if frequency.isFinite =>
        val stateWithFrequency = state
          .modify(_.powerManagement.acOutFrequency)
          .setTo(Some(frequency))
          .modify(_.powerManagement.acOutFrequencyLastUpdate)
          .setTo(Some(timestamp))
        stateWithFrequency.powerManagement.production.powerProduced match
          case Some(powerProduced)
              if powerProduced.isFinite && powerProduced >= 0f =>
            updateProduction(
              stateWithFrequency,
              powerProduced,
              frequency,
              timestamp
            )
          case _ =>
            (stateWithFrequency, Set.empty)
      case Event.Victron.GridPowerReported(powerFromNetwork)
          if powerFromNetwork.isFinite =>
        (
          state
            .modify(_.powerManagement.powerFromNetwork)
            .setTo(Some(powerFromNetwork)),
          networkPowerUIActions(powerFromNetwork)
        )
      case PowerProductionReadingError =>
        state.powerManagement.production.lastError match
          case Some(errorHappened)
              if (timestamp
                .minusMillis(config.periodAlarmWithError.toMillis)
                .isAfter(errorHappened)) =>
            // Send a new notification
            (
              state,
              Set(
                Action.SendNotification(
                  ALERT_READING_ERROR,
                  s"Hi ha error en la lectura de la potència produïda",
                  None
                ),
                Action.SetUIItemValue(
                  config.readingsStatusItem,
                  STATUS_CONTINUOUS_ERROR
                )
              )
            )
          case Some(value) =>
            // error already recorded, but not enough time to send a new notification
            (state, Set.empty)
          case None =>
            val newState = state
              .modify(_.powerManagement.production.powerAvailable)
              .setTo(None)
              .modify(_.powerManagement.production.powerProduced)
              .setTo(None)
              .modify(_.powerManagement.production.powerDiscarded)
              .setTo(None)
              .modify(_.powerManagement.production.lastError)
              .setTo(Some(timestamp))
            (
              newState,
              updateUIItemActions(0f, 0f, 0f) +
                Action.SetUIItemValue(
                  config.readingsStatusItem,
                  STATUS_TEMPORARY_ERROR
                )
            )
      case _ =>
        (state, Set.empty)
  }

  def apply(
      config: PowerAvailableProcessorConfig,
      zoneId: ZoneId
  ): SingleProcessor =
    Impl(config, zoneId)

}
