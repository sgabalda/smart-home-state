package calespiga.shared

import io.circe.syntax.*
import munit.FunSuite

final class ServerMessageSuite extends FunSuite {
  private val status = SystemStatus("Ready", 1850.0)

  test("encodes the initial snapshot with the generated wire shape") {
    val message: ServerMessage = ServerMessage.Snapshot(status)
    val json = message.asJson

    assertEquals(json.hcursor.get[String]("type").toOption, Some("snapshot"))
    assertEquals(
      json.hcursor.downField("data").get[String]("message").toOption,
      Some("Ready")
    )
    assertEquals(
      json.hcursor.downField("data").get[Double]("solarWatts").toOption,
      Some(1850.0)
    )
  }

  test("encodes subsequent updates with the same full status payload") {
    val message: ServerMessage = ServerMessage.Update(status)
    val json = message.asJson

    assertEquals(json.hcursor.get[String]("type").toOption, Some("update"))
    assertEquals(
      json.hcursor.downField("data").get[Double]("solarWatts").toOption,
      Some(1850.0)
    )
  }
}
