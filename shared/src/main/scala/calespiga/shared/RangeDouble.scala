package calespiga.shared

final case class RangeDouble private (start: Double, end: Double) {
  def isWithinInclusive(other: Double): Boolean =
    return other <= end && start <= other
  def isWithinExclusive(other: Double): Boolean =
    return other < end && start < other
}

object RangeDouble {
  def apply(start: Double, end: Double): Either[Throwable, RangeDouble] =
    if (start <= end) Right(new RangeDouble(start, end))
    else
      Left(
        new RuntimeException(
          s"Start $start should be smaller or equal to end $end"
        )
      )
}
