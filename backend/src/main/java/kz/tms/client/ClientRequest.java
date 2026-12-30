package kz.tms.client;

/** Phone and address are optional: they are only defaults for a new order. */
public record ClientRequest(String name, String contactPhone, String defaultPickupAddress) {
}
