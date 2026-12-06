import { defineStore } from 'pinia'
import { authApi } from '../api'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem('am_token') || '',
    profile: JSON.parse(localStorage.getItem('am_user') || '{}'),
    systemName: localStorage.getItem('am_system_name') || '企业资产管理系统',
    scope: {},
  }),
  actions: {
    setLogin(payload) {
      this.token = payload.token
      this.profile = payload
      localStorage.setItem('am_token', payload.token)
      localStorage.setItem('am_user', JSON.stringify(payload))
    },
    setProfile(payload) {
      this.profile = { ...this.profile, ...payload }
      localStorage.setItem('am_user', JSON.stringify(this.profile))
    },
    setSystemName(name) {
      this.systemName = name || this.systemName
      localStorage.setItem('am_system_name', this.systemName)
    },
    setScope(scope) {
      this.scope = scope || {}
    },
    async refresh() {
      if (!this.token) return null
      const profile = await authApi.me()
      this.setProfile(profile)
      return profile
    },
    logout() {
      this.token = ''
      this.profile = {}
      localStorage.removeItem('am_token')
      localStorage.removeItem('am_user')
    },
  },
})
