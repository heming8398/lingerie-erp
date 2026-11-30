const httpsApi = ''

function apiBase() {
  const platform = wx.getSystemInfoSync().platform
  if (platform === 'devtools' && !httpsApi) return 'http://127.0.0.1:18080/api/v1'
  return httpsApi.replace(/\/+$/, '')
}

module.exports = { apiBase }
