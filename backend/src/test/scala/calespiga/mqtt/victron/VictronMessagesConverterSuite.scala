package calespiga.mqtt.victron

import calespiga.config.VictronMqttConfig
import calespiga.model.Event
import calespiga.model.VictronMqttMessage
import munit.FunSuite
import scala.concurrent.duration.*

class VictronMessagesConverterSuite extends FunSuite {

  private val config = VictronMqttConfig(
    host = "localhost",
    port = 8883,
    portalId = "portal-123",
    gridConsumedPowerTopic = "N/{portalId}/system/0/Ac/Grid/L1/Power",
    homeConsumptionPowerTopic =
      "N/{portalId}/system/0/Ac/ConsumptionOnOutput/L1/Power",
    sunnyBoyProducedPowerTopic = "N/{portalId}/pvinverter/20/Ac/Power",
    batteriesTopic = "N/{portalId}/system/0/Batteries",
    acOutFrequencyTopic = "N/{portalId}/vebus/275/Ac/Out/L1/F",
    gridSetpointWriteTopic =
      "W/{portalId}/settings/0/Settings/CGwacs/AcPowerSetPoint",
    gridSetpointRampStepWatts = 300f,
    gridSetpointRampStepInterval = 1.second,
    clientId = "test-client",
    keepAlive = 30,
    username = "user",
    password = "password",
    tlsCertificatePath = "certificate.crt"
  )

  private val converter = VictronMessagesConverter(config)

  test("decodes grid power messages") {
    val message = VictronMqttMessage(
      "N/portal-123/system/0/Ac/Grid/L1/Power",
      """{"value":523}"""
    )

    assertEquals(
      converter.convert(message),
      Right(Event.Victron.GridPowerReported(523f))
    )
  }

  test("decodes grid setpoint reading messages") {
    val message = VictronMqttMessage(
      "N/portal-123/settings/0/Settings/CGwacs/AcPowerSetPoint",
      """{"value":500}"""
    )

    assertEquals(
      converter.convert(message),
      Right(Event.Victron.GridSetpointReported(500f))
    )
  }

  test("decodes home consumption power messages") {
    val message = VictronMqttMessage(
      "N/portal-123/system/0/Ac/ConsumptionOnOutput/L1/Power",
      """{"value":523}"""
    )

    assertEquals(
      converter.convert(message),
      Right(Event.Victron.HomeConsumptionPower(523f))
    )
  }

  test("decodes Sunny Boy produced power messages") {
    val message = VictronMqttMessage(
      "N/portal-123/pvinverter/20/Ac/Power",
      """{"value":523}"""
    )

    assertEquals(
      converter.convert(message),
      Right(Event.Victron.SunnyBoyProducedPower(523f))
    )
  }

  test("decodes AC out frequency messages") {
    val message = VictronMqttMessage(
      "N/portal-123/vebus/275/Ac/Out/L1/F",
      """{"value":50.1}"""
    )

    assertEquals(
      converter.convert(message),
      Right(Event.Victron.ACOutFrequencyReported(50.1f))
    )
  }

  test("decodes batteries global status messages") {
    val message = VictronMqttMessage(
      "N/portal-123/system/0/Batteries",
      """{"value":[{"active_battery_service":true,"current":-5.699999809265137,"id":"com.victronenergy.battery.socketcan_can0","instance":512,"name":"BMS bateria","power":-302,"soc":79.0,"state":2,"temperature":17.0,"voltage":53.04999923706055}]}"""
    )

    assertEquals(
      converter.convert(message),
      Right(
        Event.Victron.BatteriesGlobalStatus(
          soc = 79f,
          temperature = 17f,
          power = -302f,
          voltage = 53.04999923706055f
        )
      )
    )
  }

  test("exposes configured subscription topics") {
    assertEquals(
      converter.topics,
      Set(
        "N/portal-123/system/0/Ac/Grid/L1/Power",
        "N/portal-123/settings/0/Settings/CGwacs/AcPowerSetPoint",
        "N/portal-123/system/0/Ac/ConsumptionOnOutput/L1/Power",
        "N/portal-123/pvinverter/20/Ac/Power",
        "N/portal-123/vebus/275/Ac/Out/L1/F",
        "N/portal-123/system/0/Batteries"
      )
    )
  }
}
