package poly.asmjav203.model;

/** Outcome of an Admin or Consultant decision attempt on a pending booking. */
public enum BookingDecisionResult {
    UPDATED,
    STALE,
    SLOT_CONFLICT,
    CONSULTANT_APPROVAL_REQUIRED
}
