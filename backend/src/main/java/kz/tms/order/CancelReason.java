package kz.tms.order;

/** Why an order is cancelled, docs/requirements.md §8. OTHER needs a comment. */
public enum CancelReason {
    CLIENT_REQUEST,
    WRONG_DATA,
    DUPLICATE,
    OTHER
}
