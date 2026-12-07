package calespiga.processor

import calespiga.config.*
import scala.concurrent.duration.DurationInt

object ProcessorConfigHelper {

  val temperaturesItemsConfig: TemperaturesItemsConfig =
    TemperaturesItemsConfig(
      batteryClosetTemperatureItem = "BatteryClosetTempItem",
      electronicsTemperatureItem = "ElectronicsTempItem",
      externalTemperatureItem = "ExternalTempItem",
      goalTemperatureItem = "DummyGoalTempItem",
      highTemperatureThreshold = 30.0,
      lowTemperatureThreshold = 5.0,
      thresholdNotificationPeriod = 2.hours
    )

  val batteryFanConfig: BatteryFanConfig = BatteryFanConfig(
    batteryFanStatusItem = "BatteryFanStatusItem",
    batteryFanInconsistencyItem = "BatteryFanInconsistencyItem",
    batteryFanCommandItem = "BatteryFanCommandItem",
    batteryFanMqttTopic = "dummy/batteryFan",
    batteryFanId = "batteryFanId",
    resendInterval = 10.seconds
  )

  val electronicsFanConfig: ElectronicsFanConfig = ElectronicsFanConfig(
    electronicsFanStatusItem = "ElectronicsFanStatusItem",
    electronicsFanInconsistencyItem = "ElectronicsFanInconsistencyItem",
    electronicsFanCommandItem = "ElectronicsFanCommandItem",
    electronicsFanMqttTopic = "dummy/electronicsFan",
    electronicsFanId = "electronicsFanId",
    resendInterval = 10.seconds
  )

  val fansConfig: FansConfig = FansConfig(
    batteryFan = batteryFanConfig,
    electronicsFan = electronicsFanConfig
  )

  val temperatureFansConfig: TemperatureFansConfig = TemperatureFansConfig(
    id = "temperature-fans-processor",
    onlineStatusItem = "temperature-fans/onlineStatus",
    temperaturesItems = temperaturesItemsConfig,
    fans = fansConfig
  )

  val offlineDetectorConfig: OfflineDetectorConfig = OfflineDetectorConfig(
    timeoutDuration = 30.seconds,
    onlineText = "ONLINE",
    offlineText = "OFFLINE"
  )

  val syncDetectorConfig: SyncDetectorConfig = SyncDetectorConfig(
    timeoutDuration = 30.seconds,
    syncText = "SYNC",
    syncingText = "SYNCING",
    nonSyncText = "NON_SYNC"
  )

  val heaterConfig: HeaterConfig = HeaterConfig(
    mqttTopicForCommand = "dummy/topic",
    lastTimeHotItem = "dummy/lastTimeHot",
    energyTodayItem = "dummy/energyToday",
    statusItem = "dummyStatusItem",
    isHotItem = "dummyIsHotItem",
    resendInterval = 20.seconds,
    id = "heater-processor",
    onlineStatusItem = "dummyOnlineStatusItem",
    syncStatusItem = "dummySyncStatusItem",
    lastCommandItem = "dummyLastCommandItem",
    syncTimeoutForDynamicPower = 50.seconds,
    dynamicConsumerCode = "heater-consumer-code",
    temperatureItem = "dummyTemperatureItem",
    goalTemperatureItem = "dummyGoalTemperatureItem"
  )

  val infraredStoveConfig: InfraredStoveConfig = InfraredStoveConfig(
    mqttTopicForCommand = "infraredStove/command",
    statusItem = "infraredStove/status",
    energyTodayItem = "infraredStove/energyToday",
    resendInterval = 20.seconds,
    id = "infrared-stove-processor",
    onlineStatusItem = "infraredStove/onlineStatus",
    syncStatusItem = "infraredStove/syncStatus",
    lastCommandItem = "infraredStove/lastCommand",
    lastChangeItem = "infraredStove/lastChange",
    syncTimeoutForDynamicPower = 50.seconds,
    dynamicConsumerCode = "infrared-stove-consumer-code",
    programmedOffTimeItem = "infraredStove/programmedOffTime"
  )

  val greyWaterConfig: GreyWaterConfig = GreyWaterConfig(
    mqttTopicForCommand = "bassa/aiguagrisa/set",
    resendInterval = 20.seconds,
    id = "grey-water-processor",
    statusItem = "greyWater/status",
    modeItem = "greyWater/mode",
    startHourItem = "greyWater/startHour",
    endHourItem = "greyWater/endHour",
    scheduleDescriptionItem = "greyWater/schedule",
    syncStatusItem = "greyWater/syncStatus",
    onlineStatusItem = "greyWater/onlineStatus"
  )

  val gardenWateringConfig: GardenWateringConfig = GardenWateringConfig(
    pumpId = "pond-pump",
    manualDurationItem = "garden/watering/manualDuration",
    manualStartItem = "garden/watering/manualStart",
    scheduledDurationItem = "garden/watering/scheduledDuration",
    scheduledEnabledItem = "garden/watering/scheduledEnabled",
    periodHoursItem = "garden/watering/periodHours",
    startHourItem = "garden/watering/startHour",
    lastWateringItem = "garden/watering/lastWatering"
  )

  val pondPumpConfig: PondPumpConfig = PondPumpConfig(
    id = "pond-pump",
    mqttTopicForCommand = "pond/pump/set",
    resendInterval = 20.seconds,
    statusItem = "pond/pump/status",
    syncStatusItem = "pond/pump/syncStatus",
    controllerOnlineStatusItem = "pond/controller/onlineStatus",
    percentageItem = "pond/percentage",
    litersItem = "pond/liters",
    heightItem = "pond/height",
    circulationMqttTopicForCommand = "bassa/circulacio/set",
    circulationModeItem = "pond/circulation/mode",
    circulationStatusItem = "pond/circulation/status",
    circulationStartHourItem = "pond/circulation/startHour",
    circulationEndHourItem = "pond/circulation/endHour",
    circulationCadenceItem = "pond/circulation/cadence",
    circulationScheduleDescriptionItem = "pond/circulation/schedule",
    circulationSyncStatusItem = "pond/circulation/syncStatus"
  )

  val powerAvailableProcessorConfig: PowerAvailableProcessorConfig =
    PowerAvailableProcessorConfig(
      periodAlarmNoProduction = 15.minutes,
      acOutFrequencyMaxAge = 5.minutes,
      maxPowerAvailable = 3000f,
      powerAvailableItem = "power/powerAvailable",
      powerProducedItem = "power/powerProduced",
      powerDiscardedItem = "power/powerDiscarded",
      homeConsumptionItem = "power/homeConsumption",
      powerFromNetworkItem = "power/powerFromNetwork",
      readingsStatusItem = "power/readingsStatus"
    )

  val dynamicPowerProcessorConfig: DynamicPowerProcessorConfig =
    DynamicPowerProcessorConfig(
      dynamicFVPowerUsedItem = "dynamicFVPowerUsed",
      debouncePeriod = 2.seconds,
      gridSetpointChangeWindowWatts = 100f
    )

  val powerProcessorConfig: PowerProcessorConfig = PowerProcessorConfig(
    powerAvailable = powerAvailableProcessorConfig,
    energyToday = PowerEnergyTodayConfig(
      homeConsumptionItem = "power/homeConsumptionEnergyToday",
      maxHomeConsumptionReadingGap = 5.minutes,
      gridConsumedItem = "power/gridConsumedToday",
      gridInjectedItem = "power/gridInjectedToday",
      gridConsumedVallItem = "power/gridConsumedVallToday",
      gridConsumedPlaItem = "power/gridConsumedPlaToday",
      gridConsumedPicItem = "power/gridConsumedPicToday",
      gridInjectedVallItem = "power/gridInjectedVallToday",
      gridInjectedPlaItem = "power/gridInjectedPlaToday",
      gridInjectedPicItem = "power/gridInjectedPicToday"
    ),
    dynamicPower = dynamicPowerProcessorConfig,
    acOutFrequencyItem = "power/acOutFrequency",
    gridSetpointItem = "power/gridSetpoint"
  )

  val gridConfig: GridConfig = GridConfig(
    tariffItem = "grid/tariff",
    availablePower = 3000.0f
  )

  val carCharger = CarChargerConfig(
    statusItem = "carcharger/statusItem",
    powerItem = "carcharger/powerItem",
    energyTodayItem = "carcharger/energyTodayItem",
    chargingStatusItem = "carcharger/chargingStatusItem",
    maxGridTariffItem = "carcharger/maxGridTariffItem",
    onlineStatusItem = "carcharger/onlineStatusItem",
    syncStatusItem = "carcharger/syncStatusItem",
    offlineNotification = "El dispositiu de control del carregador no respon",
    mqttTopicForCommand = "dummy/carcharger/command",
    resendInterval = 20.seconds,
    lastCommandItem = "carcharger/lastCommand",
    id = "car-charger-processor",
    syncTimeoutForDynamicPower = 50.seconds,
    automaticOnGracePeriod = 30.seconds,
    dynamicConsumerCode = "car-charger-consumer-code",
    chargerPowerWatts = 2100f
  )

  val processorConfig: ProcessorConfig = ProcessorConfig(
    battery = BatteryConfig(
      socItem = "BatterySocItem",
      temperatureItem = "BatteryTemperatureItem",
      powerItem = "BatteryPowerItem",
      voltageItem = "BatteryVoltageItem"
    ),
    temperatureFans = temperatureFansConfig,
    offlineDetector = offlineDetectorConfig,
    syncDetector = syncDetectorConfig,
    heater = heaterConfig,
    infraredStove = infraredStoveConfig,
    greyWater = greyWaterConfig,
    gardenWatering = gardenWateringConfig,
    pondPump = pondPumpConfig,
    power = powerProcessorConfig,
    grid = gridConfig,
    carCharger = carCharger
  )
}
