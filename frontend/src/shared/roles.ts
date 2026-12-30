import type { Role } from '../api/auth'

export const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Администратор',
  DISPATCHER: 'Диспетчер',
  CLIENT: 'Клиент',
  COURIER: 'Курьер',
}
