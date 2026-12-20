package calespiga.processor.power

import calespiga.config.DynamicPowerProcessorConfig
import calespiga.model.Action
import calespiga.model.Event
import calespiga.model.State
import calespiga.processor.ProcessorConfigHelper
import calespiga.processor.power.dynamic.DynamicConsumerOrderer
import calespiga.processor.power.dynamic.DynamicConsumerOrdererStub
import calespiga.processor.power.dynamic.DynamicPowerConsumer
import calespiga.processor.power.dynamic.DynamicPowerConsumer.DynamicPowerResult
import calespiga.processor.power.dynamic.DynamicPowerConsumerStub
import calespiga.processor.power.dynamic.Power
import cats.effect.IO
import cats.implicits.*
import com.softwaremill.quicklens.*
import java.time.Instant
import munit.CatsEffectSuite
import scala.collection.mutable.ListBuffer
import scala.concurrent.duration.*

class DynamicPowerProcessorSuite extends CatsEffectSuite {

  val now = Instant.parse("2023-08-17T10:00:00Z")

  val processorConfig = ProcessorConfigHelper.dynamicPowerProcessorConfig

  private def getDynamicPowerProcessor(
      orderer: DynamicConsumerOrderer,
      consumers: Set[DynamicPowerConsumer],
      config: DynamicPowerProcessorConfig
  ) =
    DynamicPowerProcessor(
      orderer,
      consumers,
      config,
      5.minutes
    )

  private def powerState(
      powerDiscarded: Float,
      powerFromNetwork: Float = 0f,
      availableGridPower: Float = 0f
  ): State =
    State()
      .modify(_.powerManagement.production.powerDiscarded)
      .setTo(Some(powerDiscarded))
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(0f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))
      .modify(_.powerManagement.powerFromNetwork)
      .setTo(Some(powerFromNetwork))
      .modify(_.grid.availablePower)
      .setTo(Some(availableGridPower))
      .modify(_.powerManagement.acOutFrequency)
      .setTo(Some(51f))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(now))

  private val powerUpdateEvent =
    Event.Victron.SunnyBoyProducedPower(0f)

  private val trailingCycleAction =
    Action.Delayed(
      "dynamic-power-victron-cycle",
      Action.SendFeedbackEvent(Event.Victron.DynamicPowerCycleDue),
      processorConfig.debouncePeriod
    )

  test(
    "DynamicPowerProcessor respects consumer ordering from DynamicConsumerOrderer"
  ) {
    val callOrder = ListBuffer.empty[String]

    val trackingConsumer1 = DynamicPowerConsumerStub(
      usePowerStub = (state, _, _) => {
        callOrder += "consumer1"
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val trackingConsumer2 = DynamicPowerConsumerStub(
      usePowerStub = (state, _, _) => {
        callOrder += "consumer2"
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val trackingConsumer3 = DynamicPowerConsumerStub(
      usePowerStub = (state, _, _) => {
        callOrder += "consumer3"
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )

    val ordererWithTracking = DynamicConsumerOrdererStub(
      orderConsumersStub =
        (_, _) => Seq(trackingConsumer2, trackingConsumer1, trackingConsumer3)
    )

    val processor = getDynamicPowerProcessor(
      ordererWithTracking,
      Set(trackingConsumer1, trackingConsumer2, trackingConsumer3),
      processorConfig
    )

    val state = powerState(powerDiscarded = 30f)
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ =>
        assertEquals(
          callOrder.toList,
          List("consumer2", "consumer1", "consumer3"),
          "Consumers should be called in the order returned by DynamicConsumerOrderer"
        )
      )
  }

  test("sets grid setpoint when the allocation needs grid power") {
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, _) =>
        DynamicPowerResult(state, Set.empty, Power.ofGrid(500f))
    )
    val processor = getDynamicPowerProcessor(
      DynamicConsumerOrdererStub(),
      Set(consumer),
      processorConfig
    )

    processor
      .process(
        powerState(powerDiscarded = 0f, availableGridPower = 1000f),
        Event.Victron.DynamicPowerCycleDue,
        now
      )
      .map { (updatedState, actions) =>
        assertEquals(
          updatedState.powerManagement.gridSetpointGoal,
          Some(500f)
        )
        assert(actions.contains(Action.SetGridSetpoint(500f)))
      }
  }

  test("does not change grid setpoint within the configured window") {
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, _) =>
        DynamicPowerResult(state, Set.empty, Power.ofGrid(500f))
    )
    val processor = getDynamicPowerProcessor(
      DynamicConsumerOrdererStub(),
      Set(consumer),
      processorConfig
    )
    val state = powerState(
      powerDiscarded = 0f,
      availableGridPower = 1000f
    )
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(400f))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(400f))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map { (_, actions) =>
        assert(!actions.exists(_.isInstanceOf[Action.SetGridSetpoint]))
      }
  }

  test("changes grid setpoint when the difference exceeds the window") {
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, _) =>
        DynamicPowerResult(state, Set.empty, Power.ofGrid(500f))
    )
    val processor = getDynamicPowerProcessor(
      DynamicConsumerOrdererStub(),
      Set(consumer),
      processorConfig
    )
    val state = powerState(
      powerDiscarded = 0f,
      availableGridPower = 1000f
    )
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(400f))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(399f))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map { (_, actions) =>
        assert(actions.contains(Action.SetGridSetpoint(500f, Some(400f))))
      }
  }

  test("resets grid setpoint when consumers no longer need grid power") {
    val processor = getDynamicPowerProcessor(
      DynamicConsumerOrdererStub(),
      Set.empty,
      processorConfig
    )
    val state = powerState(
      powerDiscarded = 0f,
      availableGridPower = 1000f
    )
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(500f))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(500f))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map { (_, actions) =>
        assert(actions.contains(Action.SetGridSetpoint(0f, Some(500f))))
      }
  }

  test("forces zero when a small nonzero setpoint remains") {
    val processor = getDynamicPowerProcessor(
      DynamicConsumerOrdererStub(),
      Set.empty,
      processorConfig
    )
    val state = powerState(
      powerDiscarded = 0f,
      availableGridPower = 1000f
    )
      .modify(_.powerManagement.gridSetpoint)
      .setTo(Some(50f))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(50f))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map { (_, actions) =>
        assert(actions.contains(Action.SetGridSetpoint(0f, Some(50f))))
      }
  }

  test(
    "DynamicPowerProcessor distributes power correctly with decreasing amounts"
  ) {
    val powerOffered = ListBuffer.empty[Power]

    val consumer1 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(10f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.ofFv(15f))
      }
    )
    val consumer2 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(5f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.ofFv(20f))
      }
    )
    val consumer3 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.ofFv(10f))
      }
    )

    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer1, consumer2, consumer3)
    )

    val processor = getDynamicPowerProcessor(
      orderer,
      Set(consumer1, consumer2, consumer3),
      processorConfig
    )

    val powerDiscarded = 30f
    val state = powerState(powerDiscarded = powerDiscarded)
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ => {

        // Total dynamic power = powerDiscarded + currentlyUsedDynamicPower from all consumers
        // = 30 + 10 + 5 + 0 = 45
        val totalDynamicPower = Power.ofFv(45f)

        assertEquals(
          powerOffered.size,
          3,
          "All three consumers should be called"
        )
        assertEquals(
          powerOffered(0),
          totalDynamicPower,
          "First consumer gets total dynamic power"
        )
        assertEquals(
          powerOffered(1),
          totalDynamicPower - Power.ofFv(15f),
          "Second consumer gets remaining after first used 15"
        )
        assertEquals(
          powerOffered(2),
          totalDynamicPower - Power.ofFv(15f) - Power.ofFv(20f),
          "Third consumer gets remaining after first two"
        )
      })
  }

  test(
    "DynamicPowerProcessor stops offering power when remaining power is zero or negative"
  ) {
    val callCount = ListBuffer.empty[Int]

    val consumer1 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        callCount += 1
        DynamicPowerResult(state, Set.empty, Power.ofFv(25f))
      }
    )
    val consumer2 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        callCount += 2
        DynamicPowerResult(state, Set.empty, Power.ofFv(10f))
      }
    )
    val consumer3 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        callCount += 3
        DynamicPowerResult(state, Set.empty, Power.ofFv(5f))
      }
    )

    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer1, consumer2, consumer3)
    )

    val processor = getDynamicPowerProcessor(
      orderer,
      Set(consumer1, consumer2, consumer3),
      processorConfig
    )

    val powerDiscarded = 25f
    val state = powerState(powerDiscarded = powerDiscarded)
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ =>
        assertEquals(
          callCount.toList,
          List(1),
          "Only first consumer should be called as it consumes all available power"
        )
      )
  }

  test("DynamicPowerProcessor aggregates state changes from consumers") {
    import com.softwaremill.quicklens.*

    val consumer1 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        val newState =
          state
            .modify(_.powerManagement.production.powerAvailable)
            .setTo(Some(100f))
        DynamicPowerResult(newState, Set.empty, Power.ofFv(10f))
      }
    )
    val consumer2 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        val newState =
          state
            .modify(_.powerManagement.production.powerProduced)
            .setTo(Some(50f))
        DynamicPowerResult(newState, Set.empty, Power.ofFv(5f))
      }
    )

    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer1, consumer2)
    )

    val processor = getDynamicPowerProcessor(
      orderer,
      Set(consumer1, consumer2),
      processorConfig
    )

    val state = powerState(powerDiscarded = 30f)
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map((finalState, _) => {

        assertEquals(
          finalState.powerManagement.production.powerAvailable,
          Some(100f),
          "State changes from consumer1 should be preserved"
        )
        assertEquals(
          finalState.powerManagement.production.powerProduced,
          Some(50f),
          "State changes from consumer2 should be applied on top of consumer1's changes"
        )
      })
  }

  test(
    "DynamicPowerProcessor aggregates actions from consumers, plus the total"
  ) {
    val action1 = Action.SetUIItemValue("Item1", "value1")
    val action2 = Action.SetUIItemValue("Item2", "value2")
    val action3 = Action.SetUIItemValue("Item3", "value3")
    val total = Action.SetUIItemValue(
      processorConfig.dynamicFVPowerUsedItem,
      "15.0"
    )

    val consumer1 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        DynamicPowerResult(state, Set(action1), Power.ofFv(10f))
      }
    )
    val consumer2 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(0f),
      usePowerStub = (state, _, _) => {
        DynamicPowerResult(state, Set(action2, action3), Power.ofFv(5f))
      }
    )

    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer1, consumer2)
    )

    val processor = getDynamicPowerProcessor(
      orderer,
      Set(consumer1, consumer2),
      processorConfig
    )

    val state = powerState(powerDiscarded = 30f)
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map((_, actions) => {

        assertEquals(
          actions,
          Set[Action](
            action1,
            action2,
            action3,
            total,
            Action.SetGridSetpoint(0f),
            trailingCycleAction
          ),
          "All actions from consumers should be aggregated"
        )
      })
  }

  test(
    "DynamicPowerProcessor resets UI item for dynamic FV power used on StartupEvent"
  ) {
    val consumer = DynamicPowerConsumerStub()

    val orderer = DynamicConsumerOrdererStub()

    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)

    val state = State()
    val event = Event.System.StartupEvent

    processor
      .process(state, event, now)
      .map((finalState, actions) => {

        assertEquals(finalState, state, "State should not change")
        assertEquals(
          actions,
          Set[Action](
            Action.SetUIItemValue(processorConfig.dynamicFVPowerUsedItem, "0")
          ),
          "UI item reset action should be emitted"
        )
      })
  }

  test(
    "DynamicPowerProcessor calculates total dynamic power including currently used power"
  ) {
    val powerOffered = ListBuffer.empty[Power]

    val consumer1 = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofFv(20f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.ofFv(0f))
      }
    )

    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer1)
    )

    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer1), processorConfig)

    val powerDiscarded = 30f
    val state = powerState(
      powerDiscarded = powerDiscarded,
      availableGridPower = 60f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(20f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ =>
        assertEquals(
          powerOffered(0),
          Power.ofFv(50f) + Power.ofGrid(60f),
          "Total dynamic power should include the configured grid power and the consumer's current usage"
        )
      )
  }

  test(
    "DynamicPowerProcessor uses negative network power as unused FV when no power is discarded"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = -30f,
      availableGridPower = 60f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(30f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ =>
        assertEquals(
          powerOffered.head,
          Power.ofFv(30f) + Power.ofGrid(60f)
        )
      )
  }

  test(
    "DynamicPowerProcessor adds grid injection to discarded FV power"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 30f,
      powerFromNetwork = -20f,
      availableGridPower = 60f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(20f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))

    processor
      .process(state, Event.Victron.GridPowerReported(-20f), now)
      .map(_ =>
        assertEquals(
          powerOffered.head,
          Power.ofFv(50f) + Power.ofGrid(60f)
        )
      )
  }

  test(
    "DynamicPowerProcessor runs the same state-based cycle for all power input events"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val events: List[Event.EventData] = List(
      Event.Victron.SunnyBoyProducedPower(100f),
      Event.Victron.HomeConsumptionPower(500f),
      Event.Victron.ACOutFrequencyReported(50f),
      Event.Victron.GridPowerReported(20f)
    )

    events
      .traverse_ { event =>
        processor
          .process(
            powerState(
              powerDiscarded = 10f,
              powerFromNetwork = 20f,
              availableGridPower = 100f
            ),
            event,
            now
          )
          .void
      }
      .map(_ =>
        assertEquals(
          powerOffered.toList,
          List.fill(3)(Power.ofFv(10f) + Power.ofGrid(80f))
        )
      )
  }

  test(
    "DynamicPowerProcessor reduces available grid power by positive network power when FV is not unused"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = 20f,
      availableGridPower = 60f
    )
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ =>
        assertEquals(
          powerOffered.head,
          Power.ofGrid(40f)
        )
      )
  }

  test(
    "DynamicPowerProcessor adds currently used grid power back to grid headroom"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofGrid(2034.7f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = 2375.5f,
      availableGridPower = 3000f
    )
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map(_ =>
        assertEquals(
          powerOffered.head,
          Power.ofGrid(2659.2f),
          "Dynamic power should include 624.5 W of grid headroom plus 2034.7 W already used"
        )
      )
  }

  test(
    "DynamicPowerProcessor does not count grid export as FV without solar production"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = -40f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(0f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power.ofGrid(3000f)))
  }

  test(
    "DynamicPowerProcessor caps grid-export FV at fresh solar production"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = -40f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(25f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power(25f, 3000f)))
  }

  test(
    "DynamicPowerProcessor ignores grid export when solar production is stale"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 1000f,
      powerFromNetwork = -40f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(1000f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now.minusSeconds(6.minutes.toSeconds)))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power.ofGrid(3000f)))
  }

  test(
    "DynamicPowerProcessor rejects future solar production timestamps"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = -1000f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(1000f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now.plusSeconds(1)))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power.ofGrid(3000f)))
  }

  test(
    "DynamicPowerProcessor updates FV availability when production falls from 1000 W to 100 W"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val productionProcessor = PowerAvailableProcessor(
      ProcessorConfigHelper.powerAvailableProcessorConfig,
      java.time.ZoneId.of("UTC")
    )
    val productionEventTime = now.minusSeconds(1)
    val initialState = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = -1000f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.acOutFrequency)
      .setTo(Some(51.5f))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(productionEventTime))
    val (stateAt1000Watts, _) = productionProcessor.process(
      initialState,
      Event.Victron.SunnyBoyProducedPower(1000f),
      productionEventTime
    )
    val (stateAt100Watts, _) = productionProcessor.process(
      stateAt1000Watts,
      Event.Victron.SunnyBoyProducedPower(100f),
      now
    )

    processor
      .process(stateAt100Watts, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power(200f, 3000f)))
  }

  test(
    "DynamicPowerProcessor ignores discarded FV when its solar inputs are stale"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 1000f,
      powerFromNetwork = -150f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(100f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(now.minusSeconds(6.minutes.toSeconds)))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power(100f, 3000f)))
  }

  test(
    "DynamicPowerProcessor reclassifies retained FV usage when solar production is zero"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power(40f, 2160f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = 1700f,
      availableGridPower = 3000f
    )
      .modify(_.powerManagement.production.powerProduced)
      .setTo(Some(0f))
      .modify(_.powerManagement.production.powerProducedLastUpdate)
      .setTo(Some(now))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ => assertEquals(powerOffered.head, Power.ofGrid(3000f)))
  }

  test(
    "DynamicPowerProcessor includes grid setpoint in available power before usage is reported"
  ) {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.ofGrid(2100f))
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = 2100f,
      availableGridPower = 3000f
    ).modify(_.powerManagement.gridSetpoint).setTo(Some(2100f))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ =>
        assertEquals(
          powerOffered.head,
          Power.ofGrid(3000f),
          "The commanded grid power should remain available up to the grid limit"
        )
      )
  }

  test("DynamicPowerProcessor caps setpoint-adjusted grid power at the limit") {
    val powerOffered = ListBuffer.empty[Power]
    val consumer = DynamicPowerConsumerStub(
      currentlyUsedDynamicPowerStub = (_, _) => Power.ofGrid(2000f),
      usePowerStub = (state, power, _) => {
        powerOffered += power
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(
      powerDiscarded = 0f,
      powerFromNetwork = 1000f,
      availableGridPower = 3000f
    ).modify(_.powerManagement.gridSetpoint).setTo(Some(2500f))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now)
      .map(_ =>
        assertEquals(
          powerOffered.head,
          Power.ofGrid(3000f),
          "Measured usage plus setpoint must not exceed the grid limit"
        )
      )
  }

  test(
    "DynamicPowerProcessor with no consumers returns state unchanged and only total action"
  ) {
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq.empty
    )

    val processor =
      getDynamicPowerProcessor(orderer, Set.empty, processorConfig)

    val state = powerState(powerDiscarded = 30f)
    val expectedState = state
      .modify(_.powerManagement.dynamic.lastCycleAt)
      .setTo(Some(now))
      .modify(_.powerManagement.gridSetpointGoal)
      .setTo(Some(0f))
    val event = powerUpdateEvent

    processor
      .process(state, event, now)
      .map((finalState, actions) => {

        assertEquals(
          finalState,
          expectedState,
          "State should remain unchanged when there are no consumers"
        )
        assertEquals(
          actions,
          Set[Action](
            Action.SetUIItemValue(
              processorConfig.dynamicFVPowerUsedItem,
              "0.0"
            ),
            Action.SetGridSetpoint(0f),
            trailingCycleAction
          ),
          "No actions should be emitted when there are no consumers"
        )
      })
  }

  test(
    "DynamicPowerProcessor calls addMissingConsumersToState on StartupEvent and returns the result"
  ) {
    import com.softwaremill.quicklens.*

    val consumer = DynamicPowerConsumerStub()

    val expectedState = State()
      .modify(_.powerManagement.production.powerAvailable)
      .setTo(Some(999f))

    var addMissingConsumersCalled = false
    val orderer = DynamicConsumerOrdererStub(
      addMissingConsumersToStateStub = (_, consumers) => {
        addMissingConsumersCalled = true
        assertEquals(
          consumers,
          Set(consumer),
          "addMissingConsumersToState should receive the correct consumers"
        )
        expectedState
      }
    )

    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)

    val state = State()
    val event = Event.System.StartupEvent

    processor
      .process(state, event, now)
      .map((finalState, actions) => {

        assert(
          addMissingConsumersCalled,
          "addMissingConsumersToState should be called on StartupEvent"
        )
        assertEquals(
          finalState,
          expectedState,
          "State should be the one returned by addMissingConsumersToState"
        )
        assertEquals(
          actions,
          Set[Action](
            Action.SetUIItemValue(processorConfig.dynamicFVPowerUsedItem, "0")
          ),
          "UI item reset action should be emitted"
        )
      })
  }

  test(
    "StartupEvent with empty consumers list should generate only the reset action"
  ) {
    import com.softwaremill.quicklens.*

    val orderer = DynamicConsumerOrdererStub(
      addMissingConsumersToStateStub = (state, _) =>
        state.modify(_.powerManagement.dynamic.consumersOrder).setTo(Seq.empty)
    )

    val processor =
      getDynamicPowerProcessor(orderer, Set.empty, processorConfig)

    val state = State()
    val event = Event.System.StartupEvent

    processor
      .process(state, event, now)
      .map((_, actions) => {

        assertEquals(
          actions,
          Set[Action](
            Action.SetUIItemValue(processorConfig.dynamicFVPowerUsedItem, "0")
          ),
          "Only reset action should be generated for empty consumer list"
        )
      })
  }

  test(
    "StartupEvent with one consumer should generate priority action with value 1"
  ) {
    import com.softwaremill.quicklens.*

    val consumerCode = "TestConsumer1"
    val consumer = DynamicPowerConsumerStub(code = consumerCode)

    val orderer = DynamicConsumerOrdererStub(
      addMissingConsumersToStateStub = (state, _) =>
        state
          .modify(_.powerManagement.dynamic.consumersOrder)
          .setTo(Seq(consumerCode))
    )

    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)

    val state = State()
    val event = Event.System.StartupEvent

    processor
      .process(state, event, now)
      .map((_, actions) => {

        assertEquals(
          actions,
          Set[Action](
            Action.SetUIItemValue(processorConfig.dynamicFVPowerUsedItem, "0"),
            Action.SetUIItemValue(consumerCode, "1")
          ),
          "Should generate reset action and priority action with value 1"
        )
      })
  }

  test(
    "StartupEvent with multiple consumers should generate priority actions with values equal to position + 1"
  ) {
    import com.softwaremill.quicklens.*

    val consumerCode1 = "TestConsumer1"
    val consumerCode2 = "TestConsumer2"
    val consumerCode3 = "TestConsumer3"

    val consumer1 = DynamicPowerConsumerStub(code = consumerCode1)
    val consumer2 = DynamicPowerConsumerStub(code = consumerCode2)
    val consumer3 = DynamicPowerConsumerStub(code = consumerCode3)

    val orderer = DynamicConsumerOrdererStub(
      addMissingConsumersToStateStub = (state, _) =>
        state
          .modify(_.powerManagement.dynamic.consumersOrder)
          .setTo(Seq(consumerCode1, consumerCode2, consumerCode3))
    )

    val processor = getDynamicPowerProcessor(
      orderer,
      Set(consumer1, consumer2, consumer3),
      processorConfig
    )

    val state = State()
    val event = Event.System.StartupEvent

    processor
      .process(state, event, now)
      .map((_, actions) => {

        assertEquals(
          actions,
          Set[Action](
            Action.SetUIItemValue(processorConfig.dynamicFVPowerUsedItem, "0"),
            Action.SetUIItemValue(consumerCode1, "1"),
            Action.SetUIItemValue(consumerCode2, "2"),
            Action.SetUIItemValue(consumerCode3, "3")
          ),
          "Should generate reset action and priority actions with values 1, 2, and 3"
        )
      })
  }

  test("DynamicPowerProcessor debounces repeated power reports") {
    val consumerCalls = ListBuffer.empty[Instant]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, timestamp) => {
        consumerCalls += timestamp
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val config = processorConfig.copy(debouncePeriod = 2.seconds)
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), config)
    val event = powerUpdateEvent

    for {
      first <- processor.process(powerState(30f), event, now)
      withinDebounce <- processor.process(first._1, event, now.plusSeconds(1))
      atDebounceBoundary <- processor.process(
        withinDebounce._1,
        event,
        now.plusSeconds(2)
      )
    } yield {
      assertEquals(consumerCalls.toList, List(now, now.plusSeconds(2)))
      assertEquals(
        withinDebounce._1.powerManagement.dynamic.lastCycleAt,
        Some(now)
      )
      assertEquals(
        atDebounceBoundary._1.powerManagement.dynamic.lastCycleAt,
        Some(now.plusSeconds(2))
      )
      assertEquals(withinDebounce._2, Set[Action](trailingCycleAction))
    }
  }

  test("DynamicPowerProcessor ignores invalid Victron power readings") {
    val consumerCalls = ListBuffer.empty[Instant]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, timestamp) => {
        consumerCalls += timestamp
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)

    for {
      negative <- processor.process(
        powerState(30f),
        Event.Victron.SunnyBoyProducedPower(-1f),
        now
      )
      nonFinite <- processor.process(
        negative._1,
        Event.Victron.GridPowerReported(Float.PositiveInfinity),
        now.plusMillis(1)
      )
    } yield {
      assertEquals(consumerCalls.toList, List.empty)
      assertEquals(negative._2, Set.empty)
      assertEquals(nonFinite._2, Set.empty)
    }
  }

  test("DynamicPowerProcessor ignores production when frequency is stale") {
    val consumerCalls = ListBuffer.empty[Instant]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, timestamp) => {
        consumerCalls += timestamp
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val staleState = powerState(30f)
      .modify(_.powerManagement.acOutFrequencyLastUpdate)
      .setTo(Some(now.minusSeconds(600)))

    processor
      .process(
        staleState,
        Event.Victron.SunnyBoyProducedPower(100f),
        now
      )
      .map((_, actions) => {
        assertEquals(consumerCalls.toList, List.empty)
        assertEquals(actions, Set.empty)
      })
  }

  test("DynamicPowerProcessor feedback runs the trailing burst cycle") {
    val consumerCalls = ListBuffer.empty[Instant]
    val consumer = DynamicPowerConsumerStub(
      usePowerStub = (state, _, timestamp) => {
        consumerCalls += timestamp
        DynamicPowerResult(state, Set.empty, Power.zero)
      }
    )
    val orderer = DynamicConsumerOrdererStub(
      orderConsumersStub = (_, _) => Seq(consumer)
    )
    val processor =
      getDynamicPowerProcessor(orderer, Set(consumer), processorConfig)
    val state = powerState(30f)
      .modify(_.powerManagement.dynamic.lastCycleAt)
      .setTo(Some(now))

    processor
      .process(state, Event.Victron.DynamicPowerCycleDue, now.plusSeconds(1))
      .map((newState, _) => {
        assertEquals(consumerCalls.toList, List(now.plusSeconds(1)))
        assertEquals(
          newState.powerManagement.dynamic.lastCycleAt,
          Some(now.plusSeconds(1))
        )
      })
  }
}
