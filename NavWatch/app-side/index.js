import { BaseSideService } from '@zeppos/zml/base-side'

AppSideService(BaseSideService({
  onInit() {},
  async onRequest(req, res) {
    try {
      const r = await fetch({ url: 'http://127.0.0.1:8787/nav?k=bip6nav&b=' + Number((req.params && req.params.b) || 0), method: 'GET' })
      res(null, typeof r.body === 'string' ? JSON.parse(r.body) : r.body)
    } catch (e) {
      res(null, { error: true })
    }
  },
  onDestroy() {}
}))
