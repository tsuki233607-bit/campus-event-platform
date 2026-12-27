import axios from 'axios'

export const http = axios.create({
  baseURL: '/api',
  withCredentials: true,
  timeout: 15000,
})

let csrfToken = ''

export async function ensureCsrf() {
  const { data } = await http.get<{ token: string }>('/auth/csrf')
  csrfToken = data.token
  return data
}

export function clearCsrf() {
  csrfToken = ''
}

http.interceptors.request.use((config) => {
  const method = (config.method || 'get').toUpperCase()
  if (csrfToken && ['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
    config.headers.set('X-XSRF-TOKEN', csrfToken)
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error?.response?.status === 401 && !String(error.config?.url || '').includes('/auth/')) {
      window.dispatchEvent(new CustomEvent('auth-expired'))
    }
    return Promise.reject(error)
  },
)

export function errorMessage(error: unknown): string {
  const err = error as { response?: { data?: { message?: string } }; message?: string }
  return err?.response?.data?.message || err?.message || '请求失败，请稍后重试'
}
