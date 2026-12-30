package calespiga.shared

import io.circe.generic.auto._
import sttp.model.StatusCode
import sttp.tapir._
import sttp.tapir.generic.auto._
import sttp.tapir.json.circe._

object ApiContracts {
  val systemStatusEndpoint = endpoint.get
    .in("api" / "status")
    .out(jsonBody[SystemStatus])

  val batteriesClosetSettingsEndpoint = endpoint.get
    .in("api" / "forms" / "batteries-closet")
    .errorOut(statusCode(StatusCode.ServiceUnavailable).and(stringBody))
    .out(jsonBody[BatteriesClosetSettings])

  val updateBatteriesClosetSettingsEndpoint = endpoint.put
    .in("api" / "forms" / "batteries-closet")
    .in(jsonBody[BatteriesClosetSettings])
    .out(statusCode(StatusCode.NoContent))
    .errorOut(
      oneOf[String | BatteriesClosetSettings | RangeDouble](
        oneOfVariant(
          statusCode(StatusCode.ServiceUnavailable)
            .and(stringBody)
        ),
        oneOfVariant(
          statusCode(StatusCode.Conflict)
            .and(jsonBody[BatteriesClosetSettings])
        ),
        oneOfVariant(
          statusCode(StatusCode.UnprocessableEntity)
            .and(jsonBody[RangeDouble])
        )
      )
    )
}
