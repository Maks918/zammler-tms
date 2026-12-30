package kz.tms.order;

/** Why a delivery attempt failed, docs/requirements.md §4 А. OTHER needs a comment. */
public enum FailReason {
    NOT_HOME,
    NO_ANSWER,
    WRONG_ADDRESS,
    REFUSED,
    OTHER
}
