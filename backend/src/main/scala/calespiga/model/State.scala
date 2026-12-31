package calespiga.model

import calespiga.model.State.Battery
import calespiga.model.State.CarCharger
import calespiga.model.State.Fans
import calespiga.model.State.GardenWatering
import calespiga.model.State.GreyWater
import calespiga.model.State.Grid
import calespiga.model.State.Heater
import calespiga.model.State.InfraredStove
import calespiga.model.State.Pond
import calespiga.model.State.PondCirculation
import calespiga.model.State.PondPump
import calespiga.model.State.PowerManagement
import calespiga.model.State.Temperatures
import io.circe.Decoder
import io.circe.Encoder
import io.circe.generic.auto._
import sttp.tapir.Schema

case class State(
    temperatures: Temperatures = Temperatures(),
    fans: Fans = Fans(),
    heater: Heater = Heater(),
    infraredStove: InfraredStove = InfraredStove(),
    greyWater: GreyWater = GreyWater(),
    gardenWatering: GardenWatering = GardenWatering(),
    pondPump: PondPump = PondPump(),
    pond: Pond = Pond(),
    pondCirculation: PondCirculation = PondCirculation(),
    powerManagement: PowerManagement = PowerManagement(),
    grid: Grid = Grid(),
    carCharger: CarCharger = CarCharger(),
    battery: Battery = Battery()
)

object State {

  given Decoder[State] = Decoder.instance { cursor =>
    for {
      temperatures <- cursor.getOrElse[Temperatures]("temperatures")(
        Temperatures()
      )
      fans <- cursor.getOrElse[Fans]("fans")(Fans())
      heater <- cursor.getOrElse[Heater]("heater")(Heater())
      infraredStove <- cursor.getOrElse[InfraredStove]("infraredStove")(
        InfraredStove()
      )
      greyWater <- cursor.getOrElse[GreyWater]("greyWater")(GreyWater())
      gardenWatering <- cursor.getOrElse[GardenWatering]("gardenWatering")(
        GardenWatering()
      )
      pondPump <- cursor.getOrElse[PondPump]("pondPump")(PondPump())
      pond <- cursor.getOrElse[Pond]("pond")(Pond())
      pondCirculation <- cursor.getOrElse[PondCirculation]("pondCirculation")(
        PondCirculation()
      )
      powerManagement <-
        cursor.getOrElse[PowerManagement]("powerManagement")(
          PowerManagement()
        )
      grid <- cursor.getOrElse[Grid]("grid")(Grid())
      carCharger <- cursor.getOrElse[CarCharger]("carCharger")(CarCharger())
      battery <- cursor.getOrElse[Battery]("battery")(Battery())
    } yield State(
      temperatures,
      fans,
      heater,
      infraredStove,
      greyWater,
      gardenWatering,
      pondPump,
      pond,
      pondCirculation,
      powerManagement,
      grid,
      carCharger,
      battery
    )
  }

  /** tapir's built-in schemaForSet returns Schema[collection.Set[T]], not
    * Schema[immutable.Set[T]]. This given bridges the gap for any Set field in
    * the state model.
    */
  given schemaForImmutableSet[T: Schema]: Schema[Set[T]] =
    summon[Schema[T]]
      .asIterable[List]
      .uniqueItems(true)
      .map(list => Some(list.toSet))(_.toList)

  case class Temperatures(
      externalTemperature: Option[Double] = None,
      batteriesClosetTemperature: Option[Double] = None,
      electronicsTemperature: Option[Double] = None,
      goalBatteriesClosetTemperature: Double = 20.0,
      online: Option[OfflineOnlineSignal] = None
  )
  object Temperatures {
    given Decoder[Temperatures] = Decoder.instance { cursor =>
      val defaults = Temperatures()
      for {
        externalTemperature <- cursor.getOrElse[Option[Double]](
          "externalTemperature"
        )(defaults.externalTemperature)
        batteriesClosetTemperature <- cursor.getOrElse[Option[Double]](
          "batteriesClosetTemperature"
        )(defaults.batteriesClosetTemperature)
        electronicsTemperature <- cursor.getOrElse[Option[Double]](
          "electronicsTemperature"
        )(defaults.electronicsTemperature)
        goalTemperature = cursor
          .get[Double]("goalBatteriesClosetTemperature")
          .orElse(cursor.get[Double]("goalTemperature"))
          .getOrElse(defaults.goalBatteriesClosetTemperature)
        online <- cursor.getOrElse[Option[OfflineOnlineSignal]]("online")(
          defaults.online
        )
      } yield Temperatures(
        externalTemperature,
        batteriesClosetTemperature,
        electronicsTemperature,
        goalTemperature,
        online
      )
    }
  }
  case class Fans(
      fanBatteriesLatestCommandReceived: FanSignal.UserCommand =
        FanSignal.SetAutomatic,
      fanBatteriesLatestCommandSent: Option[FanSignal.ControllerState] = None,
      fanBatteriesStatus: FanSignal.ControllerState = FanSignal.Off,
      fanBatteriesLastSyncing: Option[java.time.Instant] = None,
      fanElectronicsLatestCommandReceived: FanSignal.UserCommand =
        FanSignal.SetAutomatic,
      fanElectronicsLatestCommandSent: Option[FanSignal.ControllerState] = None,
      fanElectronicsStatus: FanSignal.ControllerState = FanSignal.Off,
      fanElectronicsLastSyncing: Option[java.time.Instant] = None
  )

  case class Heater(
      status: Option[HeaterSignal.ControllerState] = None,
      lastCommandSent: Option[HeaterSignal.ControllerState] = None,
      lastCommandReceived: Option[HeaterSignal.UserCommand] = None,
      lastChange: Option[java.time.Instant] = None,
      isHot: HeaterSignal.HeaterTermostateState = HeaterSignal.Cold,
      lastTimeHot: Option[java.time.Instant] = None,
      energyToday: Float = 0.0f,
      lastSyncing: Option[java.time.Instant] = None,
      temperature: Option[Double] = None,
      goalTemperature: Double = 40.0,
      online: Option[OfflineOnlineSignal] = None
  )

  case class InfraredStove(
      status: Option[InfraredStoveSignal.ControllerState] = None,
      lastCommandSent: Option[InfraredStoveSignal.ControllerState] = None,
      lastCommandReceived: Option[InfraredStoveSignal.UserCommand] = None,
      lastChange: Option[java.time.Instant] = None,
      manualMaxTimeMinutes: Option[Int] = None,
      lastSetManual: Option[java.time.Instant] = None,
      lastTimeConnected: Option[java.time.Instant] = None,
      energyToday: Float = 0.0f,
      lastOnline: Option[java.time.Instant] = None,
      lastSyncing: Option[java.time.Instant] = None
  )

  case class GreyWater(
      mode: GreyWaterMode = GreyWaterMode.Off,
      startHour: Int = 16,
      endHour: Int = 18,
      pumpOn: Option[Boolean] = None,
      lastCommandSent: Option[Boolean] = None,
      lastSyncing: Option[java.time.Instant] = None,
      online: Option[OfflineOnlineSignal] = None
  )

  case class GardenWatering(
      manualDurationMinutes: Int = 10,
      scheduledDurationMinutes: Int = 10,
      scheduledEnabled: Boolean = true,
      periodHours: Int = 24,
      startHour: Int = 22,
      activeUntil: Option[java.time.Instant] = None,
      lastWatering: Option[java.time.Instant] = None,
      nextScheduledAt: Option[java.time.Instant] = None
  )
  object GardenWatering {
    given Decoder[GardenWatering] = Decoder.instance { cursor =>
      val defaults = GardenWatering()
      for {
        manualDurationMinutes <- cursor.getOrElse[Int]("manualDurationMinutes")(
          defaults.manualDurationMinutes
        )
        scheduledDurationMinutes <-
          cursor.getOrElse[Int]("scheduledDurationMinutes")(
            defaults.scheduledDurationMinutes
          )
        scheduledEnabled <- cursor.getOrElse[Boolean]("scheduledEnabled")(
          defaults.scheduledEnabled
        )
        periodHours <- cursor.getOrElse[Int]("periodHours")(
          defaults.periodHours
        )
        startHour <- cursor.getOrElse[Int]("startHour")(defaults.startHour)
        activeUntil <- cursor.getOrElse[Option[java.time.Instant]](
          "activeUntil"
        )(defaults.activeUntil)
        lastWatering <- cursor.getOrElse[Option[java.time.Instant]](
          "lastWatering"
        )(defaults.lastWatering)
        nextScheduledAt <- cursor.getOrElse[Option[java.time.Instant]](
          "nextScheduledAt"
        )(defaults.nextScheduledAt)
      } yield GardenWatering(
        manualDurationMinutes,
        scheduledDurationMinutes,
        scheduledEnabled,
        periodHours,
        startHour,
        activeUntil,
        lastWatering,
        nextScheduledAt
      )
    }
  }

  case class PondPump(
      status: Option[Boolean] = None,
      lastCommandSent: Option[Boolean] = None,
      lastSyncing: Option[java.time.Instant] = None,
      online: Option[OfflineOnlineSignal] = None
  )
  case class Pond(
      percentage: Option[Double] = None,
      liters: Option[Double] = None,
      height: Option[Double] = None
  )
  case class PondCirculation(
      selectedMode: PondCirculationMode = PondCirculationMode.Depuradora,
      lastCommandSent: Option[PondCirculationCommand] = None,
      status: Option[PondCirculationStatus] = None,
      lastSyncing: Option[java.time.Instant] = None,
      startHour: Int = 10,
      endHour: Int = 17,
      cadencePercentage: Int = 30
  )
  object PondCirculation {
    given Decoder[PondCirculation] = Decoder.instance { cursor =>
      val defaults = PondCirculation()
      for {
        selectedMode <- cursor.getOrElse[PondCirculationMode](
          "selectedMode"
        )(defaults.selectedMode)
        lastCommandSent <- cursor.getOrElse[Option[PondCirculationCommand]](
          "lastCommandSent"
        )(defaults.lastCommandSent)
        status <- cursor.getOrElse[Option[PondCirculationStatus]]("status")(
          defaults.status
        )
        lastSyncing <- cursor.getOrElse[Option[java.time.Instant]](
          "lastSyncing"
        )(defaults.lastSyncing)
        startHour <- cursor.getOrElse[Int]("startHour")(defaults.startHour)
        endHour <- cursor.getOrElse[Int]("endHour")(defaults.endHour)
        cadencePercentage <- cursor.getOrElse[Int]("cadencePercentage")(
          defaults.cadencePercentage
        )
      } yield PondCirculation(
        selectedMode,
        lastCommandSent,
        status,
        lastSyncing,
        startHour,
        endHour,
        cadencePercentage
      )
    }
  }

  case class PowerManagement(
      production: PowerProduction = PowerProduction(),
      dynamic: DynamicPower = DynamicPower(),
      homeConsumption: Option[Float] = None,
      powerFromNetwork: Option[Float] = None,
      gridSetpoint: Option[Float] = None,
      gridSetpointGoal: Option[Float] = None,
      acOutFrequency: Option[Float] = None,
      acOutFrequencyLastUpdate: Option[java.time.Instant] = None,
      energyToday: PowerEnergyToday = PowerEnergyToday()
  )
  object PowerManagement {
    // Keep this nested state schema derivation bounded as the top-level state grows.
    given Schema[PowerManagement] = Schema.derived
    given Encoder[PowerManagement] = io.circe.generic.semiauto.deriveEncoder

    given Decoder[PowerManagement] = Decoder.instance { cursor =>
      for {
        production <- cursor.getOrElse[PowerProduction]("production")(
          PowerProduction()
        )
        dynamic <- cursor.getOrElse[DynamicPower]("dynamic")(DynamicPower())
        homeConsumption <-
          cursor.getOrElse[Option[Float]]("homeConsumption")(None)
        powerFromNetwork <-
          cursor.getOrElse[Option[Float]]("powerFromNetwork")(None)
        gridSetpoint <- cursor.getOrElse[Option[Float]]("gridSetpoint")(None)
        gridSetpointGoal <-
          cursor.getOrElse[Option[Float]]("gridSetpointGoal")(None)
        acOutFrequency <-
          cursor.getOrElse[Option[Float]]("acOutFrequency")(None)
        acOutFrequencyLastUpdate <-
          cursor
            .getOrElse[Option[java.time.Instant]]("acOutFrequencyLastUpdate")(
              None
            )
        energyToday <-
          cursor.getOrElse[PowerEnergyToday]("energyToday")(
            PowerEnergyToday()
          )
      } yield PowerManagement(
        production,
        dynamic,
        homeConsumption,
        powerFromNetwork,
        gridSetpoint,
        gridSetpointGoal,
        acOutFrequency,
        acOutFrequencyLastUpdate,
        energyToday
      )
    }
  }

  case class PowerEnergyToday(
      day: Option[String] = None,
      homeConsumptionWh: Float = 0f,
      gridConsumedWh: Float = 0f,
      gridInjectedWh: Float = 0f,
      gridConsumedVallWh: Float = 0f,
      gridConsumedPlaWh: Float = 0f,
      gridConsumedPicWh: Float = 0f,
      gridInjectedVallWh: Float = 0f,
      gridInjectedPlaWh: Float = 0f,
      gridInjectedPicWh: Float = 0f,
      lastHomeConsumptionPower: Option[Float] = None,
      lastHomeConsumptionPowerUpdate: Option[java.time.Instant] = None,
      lastGridPower: Option[Float] = None,
      lastGridPowerUpdate: Option[java.time.Instant] = None,
      lastGridTariff: Option[GridTariff] = None
  )
  object PowerEnergyToday {
    given Schema[PowerEnergyToday] = Schema.derived
  }

  case class PowerProduction(
      powerAvailable: Option[Float] = None,
      powerProduced: Option[Float] = None,
      powerProducedLastUpdate: Option[java.time.Instant] = None,
      powerDiscarded: Option[Float] = None,
      lastUpdate: Option[java.time.Instant] = None,
      lastProducedPower: Option[java.time.Instant] = None
  )
  object PowerProduction {
    given Schema[PowerProduction] = Schema.derived
  }

  case class DynamicPower(
      consumersOrder: Seq[String] = Seq.empty,
      lastCycleAt: Option[java.time.Instant] = None
  )
  object DynamicPower {
    given Schema[DynamicPower] = Schema.derived
    given Decoder[DynamicPower] = Decoder.instance { cursor =>
      for {
        consumersOrder <-
          cursor.getOrElse[Seq[String]]("consumersOrder")(Seq.empty)
        lastCycleAt <-
          cursor.getOrElse[Option[java.time.Instant]]("lastCycleAt")(None)
      } yield DynamicPower(consumersOrder, lastCycleAt)
    }
  }

  case class Grid(
      currentTariff: Option[GridTariff] = None,
      availablePower: Option[Float] = None
  )

  case class CarCharger(
      switchStatus: Option[CarChargerSignal.ControllerState] = None,
      lastCommandSent: Option[CarChargerSignal.ControllerState] = None,
      lastCommandReceived: Option[CarChargerSignal.UserCommand] = None,
      lastChange: Option[java.time.Instant] = None,
      lastSyncing: Option[java.time.Instant] = None,
      automaticOnSince: Option[java.time.Instant] = None,
      currentPowerWatts: Option[Float] = None,
      plannedDynamicFVPower: Option[Float] = None,
      plannedDynamicGridPower: Option[Float] = None,
      maxGridTariff: Option[BatteryChargeTariff] = None,
      lastEnergyUpdate: Option[java.time.Instant] = None,
      lastAccumulatedEnergyWh: Option[Float] = None,
      accumulatedAtDayStartWh: Option[Float] = None,
      online: Option[OfflineOnlineSignal] = None,
      chargingStatus: Option[CarChargerChargingStatus] = None
  )

  case class Battery(
      soc: Option[Float] = None,
      temperature: Option[Float] = None,
      power: Option[Float] = None,
      voltage: Option[Float] = None
  )

}
