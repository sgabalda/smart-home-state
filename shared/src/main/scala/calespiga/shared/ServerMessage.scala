package calespiga.shared

import io.circe.Encoder
import io.circe.Json
import io.circe.generic.auto.*
import io.circe.syntax.*

sealed trait ServerMessage

object ServerMessage {
  final case class Snapshot(data: SystemStatus) extends ServerMessage
  final case class Update(data: SystemStatus) extends ServerMessage

  given Encoder[ServerMessage] = Encoder.instance {
    case Snapshot(data) =>
      Json.obj("type" -> Json.fromString("snapshot"), "data" -> data.asJson)
    case Update(data) =>
      Json.obj("type" -> Json.fromString("update"), "data" -> data.asJson)
  }
}
