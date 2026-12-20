package calespiga.processor.power

import calespiga.config.DynamicPowerProcessorConfig
import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.Event.System.StartupEvent
import calespiga.model.State
import calespiga.processor.EffectfulProcessor
import calespiga.processor.power.dynamic.DynamicConsumerOrderer
import calespiga.processor.power.dynamic.DynamicPowerConsumer
import calespiga.processor.power.dynamic.Power
import cats.effect.IO
import cats.implicits.*
import com.softwaremill.quicklens.*
import java.time.Instant
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger
import scala.concurrent.duration.FiniteDuration

object DynamicPowerProcessor {

  private given logger: Logger[IO] = Slf4jLogger.getLogger[IO]

  private final case class Impl(
      consumerOrderer: DynamicConsumerOrderer,
      consumers: Set[DynamicPowerConsumer],
      config: DynamicPowerProcessorConfig,
      acOutFrequencyMaxAge: FiniteDuration
  ) extends EffectfulProcessor {

    private def processDynamicPower(
        state: State,
        timestamp: Instant,
        unusedFvPower: Power,
        unusedGridPower: Power,
        solarFvCapacity: Float
    ): IO[(State, Set[Action], Power)] =
      val orderedConsumers = consumerOrderer.orderConsumers(state, consumers)

      for {
        _ <- logger.info(
          s"Processing dynamic power for consumers in this order: ${orderedConsumers.map(_.uniqueCode).mkString(", ")}"
        )
        reportedDynamicUsedPower <- orderedConsumers
          .traverse(_.currentlyUsedDynamicPower(state, timestamp))
          .map(_.fold(Power.zero)(_ + _))
        supportedFvUsage = math.min(
          reportedDynamicUsedPower.fv.max(0f),
          solarFvCapacity
        )
        unsupportedFvUsage =
          (reportedDynamicUsedPower.fv - supportedFvUsage).max(0f)
        dynamicUsedPower = Power(
          supportedFvUsage,
          reportedDynamicUsedPower.grid + unsupportedFvUsage
        )

        // The power meter already includes existing dynamic loads. Add their
        // reported usage back so those loads can be kept or reassigned. FV
        // usage is only retained up to fresh measured production and
        // discarded capacity derived from fresh solar and frequency readings.
        // The grid setpoint also represents allocated dynamic power before
        // device telemetry reports it, so use whichever amount is greater.
        gridSetpointPower = state.powerManagement.gridSetpoint
          .filter(_.isFinite)
          .map(_.max(0f))
          .getOrElse(0f)
        gridPowerIncludingDynamicLoads =
          unusedGridPower.grid + math.max(
            dynamicUsedPower.grid,
            gridSetpointPower
          )
        totalGridPower = state.grid.availablePower
          .filter(_.isFinite)
          .map(maxAvailablePower =>
            math.min(
              gridPowerIncludingDynamicLoads,
              maxAvailablePower.max(0f)
            )
          )
          .getOrElse(gridPowerIncludingDynamicLoads)
        _ <- logger.info(
          s"Available grid power calculation: configuredLimit=${state.grid.availablePower}, " +
            s"powerFromNetwork=${state.powerManagement.powerFromNetwork}, " +
            s"gridSetpoint=${state.powerManagement.gridSetpoint}, " +
            s"unusedGridPower=$unusedGridPower, " +
            s"dynamicUsedGridPower=${dynamicUsedPower.grid}, " +
            s"gridPowerBeforeLimit=$gridPowerIncludingDynamicLoads, " +
            s"availableGridPower=$totalGridPower"
        )
        totalDynamicPower = Power(
          unusedFvPower.fv + dynamicUsedPower.fv,
          totalGridPower
        )

        _ <- logger.info(
          s"Total dynamic power available: $totalDynamicPower (unusedFvPower: $unusedFvPower, unusedGridPower: $unusedGridPower, dynamicUsedPower: $dynamicUsedPower)"
        )

        // we can in the future save the power assigned to each consumer and at the end
        // display it in an UI item or similar

        (finalState, finalActions, remainingPower, totalDynamicPowerUsed) <-
          orderedConsumers.foldM(
            (state, Set.empty[Action], totalDynamicPower, Power.zero)
          ) {
            case (
                  (
                    currentState,
                    currentActions,
                    remainingPower,
                    currentPowerUsed
                  ),
                  consumer
                ) =>
              if (remainingPower <= Power.zero) {
                IO.pure(
                  (currentState, currentActions, Power.zero, currentPowerUsed)
                )
              } else {

                consumer.usePower(currentState, remainingPower, timestamp).map {
                  result =>
                    (
                      result.state,
                      currentActions ++ result.actions,
                      remainingPower - result.powerUsed,
                      currentPowerUsed + result.powerUsed
                    )
                }
              }
          }
        _ <- logger.info(
          s"Dynamic power processing completed. Total dynamic power used: $totalDynamicPowerUsed, remaining power: $remainingPower"
        )
        updatedGridSetpointGoal = updateGridSetpointGoal(
          state.powerManagement.gridSetpointGoal,
          totalDynamicPowerUsed.grid
        )
        stateWithGridSetpointGoal = updatedGridSetpointGoal match
          case Some(goal) =>
            finalState
              .modify(_.powerManagement.gridSetpointGoal)
              .setTo(Some(goal))
          case None => finalState
        gridSetpointActions = updatedGridSetpointGoal
          .map(goal =>
            Action.SetGridSetpoint(
              goal,
              state.powerManagement.gridSetpoint
            )
          )
          .toSet
      } yield (
        stateWithGridSetpointGoal,
        finalActions + Action.SetUIItemValue(
          config.dynamicFVPowerUsedItem,
          totalDynamicPowerUsed.fv.toString
        ) ++ gridSetpointActions,
        totalDynamicPowerUsed
      )

    private val dynamicCycleScheduledId =
      "dynamic-power-victron-cycle"

    private def acOutFrequencyIsFresh(
        state: State,
        timestamp: Instant
    ): Boolean =
      state.powerManagement.acOutFrequency.exists(_.isFinite) &&
        state.powerManagement.acOutFrequencyLastUpdate.exists { lastUpdate =>
          val cutoff =
            timestamp.minusMillis(acOutFrequencyMaxAge.toMillis)
          !lastUpdate.isBefore(cutoff) && !lastUpdate.isAfter(timestamp)
        }

    private def solarProductionReadingIsFresh(
        state: State,
        timestamp: Instant
    ): Boolean =
      val cutoff = timestamp.minusMillis(acOutFrequencyMaxAge.toMillis)
      state.powerManagement.production.powerProduced.exists { powerProduced =>
        powerProduced.isFinite && powerProduced >= 0f &&
        state.powerManagement.production.powerProducedLastUpdate.exists {
          lastUpdate =>
            !lastUpdate.isBefore(cutoff) && !lastUpdate.isAfter(timestamp)
        }
      }

    private def currentSolarProduction(
        state: State,
        timestamp: Instant
    ): Float =
      val production = state.powerManagement.production
      if (solarProductionReadingIsFresh(state, timestamp))
        production.powerProduced
          .filter(_.isFinite)
          .getOrElse(0f)
          .max(0f)
      else 0f

    private def currentDiscardedSolarPower(
        state: State,
        timestamp: Instant
    ): Float =
      if (
        solarProductionReadingIsFresh(state, timestamp) &&
        acOutFrequencyIsFresh(state, timestamp)
      )
        state.powerManagement.production.powerDiscarded
          .filter(_.isFinite)
          .getOrElse(0f)
          .max(0f)
      else 0f

    private def runDynamicPower(
        state: State,
        timestamp: Instant
    ): IO[(State, Set[Action])] = {
      val discardedFvPower = currentDiscardedSolarPower(state, timestamp)
      val powerFromNetwork = state.powerManagement.powerFromNetwork
        .filter(_.isFinite)
        .getOrElse(0f)
      val solarProduction = currentSolarProduction(state, timestamp)
      val exportedGridPower = math.max(0f, -powerFromNetwork)
      val unusedFvPower = Power.ofFv(
        discardedFvPower + math.min(solarProduction, exportedGridPower)
      )
      val unusedGridWatts = state.grid.availablePower
        .filter(_.isFinite)
        .map { availablePower =>
          math.max(0f, availablePower - math.max(0f, powerFromNetwork))
        }
        .getOrElse(0f)
      val unusedGridPower = Power.ofGrid(unusedGridWatts)

      for {
        _ <- logger.info(
          s"Starting a dynamic power cycle: unusedFvPower: $unusedFvPower, unusedGridPower: $unusedGridPower"
        )
        (stateAfter, actions, totalDynamicUsed) <-
          processDynamicPower(
            state,
            timestamp,
            unusedFvPower,
            unusedGridPower,
            discardedFvPower + solarProduction
          )
        stateWithLastCycle = stateAfter
          .modify(_.powerManagement.dynamic.lastCycleAt)
          .setTo(Some(timestamp))
        _ <- logger.info(s"Current dynamic power usage: $totalDynamicUsed")
      } yield (stateWithLastCycle, actions)
    }

    private def updateGridSetpointGoal(
        currentGridSetpointGoal: Option[Float],
        requiredGridPower: Float
    ): Option[Float] =
      if (!requiredGridPower.isFinite || requiredGridPower < 0f)
        None
      else {
        val isAlreadySet = currentGridSetpointGoal
          .filter(_.isFinite)
          .exists { current =>
            if (requiredGridPower == 0f) current == 0f
            else
              math.abs(requiredGridPower - current) <=
                config.gridSetpointChangeWindowWatts
          }
        if (isAlreadySet) None else Some(requiredGridPower)
      }

    override def process(
        state: State,
        eventData: Event.EventData,
        timestamp: Instant
    ): IO[(State, Set[Action])] = eventData match
      case StartupEvent =>
        val stateWithConsumers = consumerOrderer.addMissingConsumersToState(
          state,
          consumers
        )
        IO.pure(
          stateWithConsumers,
          Set(Action.SetUIItemValue(config.dynamicFVPowerUsedItem, "0")) ++
            stateWithConsumers.powerManagement.dynamic.consumersOrder.zipWithIndex
              .map { case (consumerCode, index) =>
                Action.SetUIItemValue(
                  item = consumerCode,
                  value = (index + 1).toString
                )
              }
        )

      case Event.Victron.DynamicPowerCycleDue =>
        runDynamicPower(state, timestamp)

      case Event.Victron.SunnyBoyProducedPower(watts)
          if watts.isFinite && watts >= 0f &&
            acOutFrequencyIsFresh(state, timestamp) =>
        val trailingCycleAction = Action.Delayed(
          dynamicCycleScheduledId,
          Action.SendFeedbackEvent(Event.Victron.DynamicPowerCycleDue),
          config.debouncePeriod
        )
        val debounceUntil = state.powerManagement.dynamic.lastCycleAt
          .map(_.plusMillis(config.debouncePeriod.toMillis))
        if (debounceUntil.exists(timestamp.isBefore)) {
          logger
            .info(
              s"Skipping immediate dynamic power cycle due to debounce period until $debounceUntil"
            )
            .as((state, Set(trailingCycleAction)))
        } else {
          runDynamicPower(state, timestamp).map { (nextState, actions) =>
            (nextState, actions + trailingCycleAction)
          }
        }

      case Event.Victron.ACOutFrequencyReported(frequency)
          if frequency.isFinite &&
            state.powerManagement.acOutFrequencyLastUpdate.contains(
              timestamp
            ) =>
        val trailingCycleAction = Action.Delayed(
          dynamicCycleScheduledId,
          Action.SendFeedbackEvent(Event.Victron.DynamicPowerCycleDue),
          config.debouncePeriod
        )
        val debounceUntil = state.powerManagement.dynamic.lastCycleAt
          .map(_.plusMillis(config.debouncePeriod.toMillis))
        if (debounceUntil.exists(timestamp.isBefore)) {
          logger
            .info(
              s"Skipping immediate dynamic power cycle due to debounce period until $debounceUntil"
            )
            .as((state, Set(trailingCycleAction)))
        } else {
          runDynamicPower(state, timestamp).map { (nextState, actions) =>
            (nextState, actions + trailingCycleAction)
          }
        }

      case Event.Victron.GridPowerReported(watts)
          if watts.isFinite &&
            state.powerManagement.powerFromNetwork.contains(watts) =>
        val trailingCycleAction = Action.Delayed(
          dynamicCycleScheduledId,
          Action.SendFeedbackEvent(Event.Victron.DynamicPowerCycleDue),
          config.debouncePeriod
        )
        val debounceUntil = state.powerManagement.dynamic.lastCycleAt
          .map(_.plusMillis(config.debouncePeriod.toMillis))
        if (debounceUntil.exists(timestamp.isBefore)) {
          logger
            .info(
              s"Skipping immediate dynamic power cycle due to debounce period until $debounceUntil"
            )
            .as((state, Set(trailingCycleAction)))
        } else {
          runDynamicPower(state, timestamp).map { (nextState, actions) =>
            (nextState, actions + trailingCycleAction)
          }
        }

      case _ =>
        IO.pure((state, Set.empty))

  }

  def apply(
      consumerOrderer: DynamicConsumerOrderer,
      consumers: Set[DynamicPowerConsumer],
      config: DynamicPowerProcessorConfig,
      acOutFrequencyMaxAge: FiniteDuration
  ): EffectfulProcessor =
    Impl(
      consumerOrderer,
      consumers,
      config,
      acOutFrequencyMaxAge
    )

}
