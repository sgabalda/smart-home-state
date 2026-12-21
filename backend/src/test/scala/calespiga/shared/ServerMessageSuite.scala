package calespiga.shared

import io.circe.syntax.*
import munit.FunSuite

final class ServerMessageSuite extends FunSuite {
  private val status = SystemStatus(
    SystemStatus.Energy(1850.0, 125.0, -420.0, 1300.0, 250.0, 72.0),
    SystemStatus.Temperatures(26.0)
  )

  test("encodes the initial snapshot with the generated wire shape") {
    val message: ServerMessage = ServerMessage.Snapshot(status)
    val json = message.asJson

    assertEquals(json.hcursor.get[String]("type").toOption, Some("snapshot"))
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("solarWatts")
        .toOption,
      Some(1850.0)
    )
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("solarDiscardedWatts")
        .toOption,
      Some(125.0)
    )
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("gridWatts")
        .toOption,
      Some(-420.0)
    )
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("homeConsumptionWatts")
        .toOption,
      Some(1300.0)
    )
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("batteryWatts")
        .toOption,
      Some(250.0)
    )
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("batterySoc")
        .toOption,
      Some(72.0)
    )
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("temperatures")
        .get[Double]("batteryCelsius")
        .toOption,
      Some(26.0)
    )
  }

  test("encodes subsequent updates with the same full status payload") {
    val message: ServerMessage = ServerMessage.Update(status)
    val json = message.asJson

    assertEquals(json.hcursor.get[String]("type").toOption, Some("update"))
    assertEquals(
      json.hcursor
        .downField("data")
        .downField("energy")
        .get[Double]("solarWatts")
        .toOption,
      Some(1850.0)
    )
  }
}
