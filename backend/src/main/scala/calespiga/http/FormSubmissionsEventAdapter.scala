package calespiga.http

import calespiga.model.Event
import com.softwaremill.quicklens.*
import java.time.Instant

/** Converts each of the form submissions to the corresponding event and its
  * metadata if required
  */
object FormSubmissionsEventAdapter {
  def apply(submission: FormSubmission, now: Instant): Event = {
    submission.data match
      case Event.Temperature.BatteriesClosetSettingsChanged(_, _) =>
        Event(
          now,
          submission.data,
          Some(
            Event.RevisionMetadata(
              checkWithRevision = rev => {
                if (
                  submission.startupId == rev.startupId &&
                  submission.revisionToCheck == rev.batteriesClosetRevision
                ) {
                  Some(rev.modify(_.batteriesClosetRevision).using(_ + 1))
                } else None
              },
              signalConfirmation = submission.success
            )
          )
        )

  }
}
