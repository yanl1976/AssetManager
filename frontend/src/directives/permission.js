const ROLE_DEFAULTS = {
  device_manager: [
    'asset_add', 'asset_edit', 'assets_export', 'assets_import',
    'asset_borrow', 'asset_return', 'asset_scrap', 'scrap_list',
    'tool_exchange', 'repair_list', 'basic_edit',
  ],
  stock_manager: ['stock_in', 'stock_out', 'stock_view', 'basic_edit'],
}

function profile() {
  try { return JSON.parse(localStorage.getItem('am_user') || '{}') } catch { return {} }
}

function hasPermission(permission) {
  const user = profile()
  if (user.role === 'admin') return true
  let permissions = user.permissions || []
  if (typeof permissions === 'string') permissions = permissions.split(',').map(x => x.trim()).filter(Boolean)
  const defaults = ROLE_DEFAULTS[user.role] || []
  return permissions.includes(permission) || defaults.includes(permission)
}

export default {
  mounted(el, binding) {
    const values = Array.isArray(binding.value) ? binding.value : [binding.value]
    if (!values.some(hasPermission)) el.style.display = 'none'
  },
}
