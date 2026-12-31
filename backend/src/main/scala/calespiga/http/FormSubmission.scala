package calespiga.http

import calespiga.model.Event._
import cats.effect._

final case class FormSubmission(
    data: FormData,
    startupId: String,
    revisionToCheck: Long,
    success: Deferred[IO, Boolean]
)
