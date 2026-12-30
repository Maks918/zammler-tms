import type { CourierOrder } from '../../api/courier'

/** Where the courier goes with this order now, and who is there. */
export function pointOf(order: CourierOrder) {
  const toSender = ['ASSIGNED', 'RETURNING', 'RETURNED'].includes(order.status)
  return toSender
    ? { address: order.pickupAddress, name: order.senderName, phone: order.senderPhone, toSender }
    : { address: order.deliveryAddress, name: order.recipientName, phone: order.recipientPhone, toSender }
}

export const mapLink = (address: string) => `https://2gis.kz/almaty/search/${encodeURIComponent(address)}`
