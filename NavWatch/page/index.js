import { BasePage } from '@zeppos/zml/base-page'
import { createWidget, widget, prop, align, text_style, event } from '@zos/ui'
import { setPageBrightTime, resetPageBrightTime, pauseDropWristScreenOff, resetDropWristScreenOff,
  setWakeUpRelaunch, getBrightness, setBrightness, getAutoBrightness, setAutoBrightness } from '@zos/display'
import { Vibrator, Battery, VIBRATOR_SCENE_SHORT_STRONG, VIBRATOR_SCENE_DURATION } from '@zos/sensor'
import { create, id } from '@zos/media'

const vibrator = new Vibrator()
const battery = new Battery()
const NAMES = ['turn_left', 'turn_right', 'straight', 'slight_left', 'slight_right',
  'sharp_left', 'sharp_right', 'u_turn', 'roundabout', 'arrived', 'rerouting']
const box = (y, h, size) => ({ x: 10, y, w: 370, h, text_size: size, align_h: align.CENTER_H,
  align_v: align.CENTER_V, text_style: text_style.WRAP })
const shorten = (s) => {
  const t = (s || '').replace(/Highway/g, 'Hwy').replace(/Road/g, 'Rd').replace(/Street/g, 'St')
  return t.length > 30 ? t.slice(0, 29) + '…' : t
}

Page(BasePage({
  state: { alive: true, key: '', level: 0, lost: false, glance: null, last: null,
    seen: 0, start: 0, length: '', dim: false, timer: null, second: null, watchdog: null },
  build() {
    setPageBrightTime({ brightTime: 10800000 })
    pauseDropWristScreenOff({ duration: 10800000 })
    setWakeUpRelaunch({ relaunch: true })
    this.saved = { level: getBrightness(), auto: getAutoBrightness() }
    const back = createWidget(widget.FILL_RECT, { x: 0, y: 0, w: 390, h: 450, color: 0x000000 })
    this.arrow = createWidget(widget.IMG, { x: 135, y: 55, src: 'straight.png' })
    this.distance = createWidget(widget.TEXT, { ...box(175, 64, 58), color: 0xffffff, text: '' })
    this.bar = createWidget(widget.FILL_RECT, { x: 30, y: 242, w: 330, h: 8, radius: 4, color: 0xffc629 })
    this.bar.setProperty(prop.VISIBLE, false)
    this.road = createWidget(widget.TEXT, { ...box(254, 84, 32), color: 0xffffff, text: '' })
    this.trip = createWidget(widget.TEXT, { ...box(340, 38, 28), color: 0x9a9a9a, text: '' })
    this.status = createWidget(widget.TEXT, { ...box(382, 38, 26), color: 0xffb000, text: 'Connecting...' })
    const tap = () => {
      const d = this.state.last
      this.state.glance = !(this.state.glance === null ? d && d.glance : this.state.glance)
      if (d) this.draw(d)
    }
    ;[back, this.arrow, this.distance, this.road].forEach((w) => w.addEventListener(event.CLICK_UP, tap))
    this.state.seen = Date.now()
    this.watch()
    this.poll()
  },
  watch() {
    if (Date.now() - this.state.seen > 6000) this.lose()
    this.state.watchdog = setTimeout(() => this.watch(), 2000)
  },
  text(w, value) { w.setProperty(prop.TEXT, value || '') },
  image(name, color, big) {
    const size = big ? 220 : 120
    this.arrow.setProperty(prop.MORE, { x: (390 - size) / 2, y: 55, w: size, h: size,
      src: (big ? 'b_' : '') + color + name + '.png' })
  },
  dim(on) {
    if (on === this.state.dim) return
    this.state.dim = on
    if (on) {
      this.saved = { level: getBrightness(), auto: getAutoBrightness() }
      setAutoBrightness({ autoBright: false })
      setBrightness({ brightness: 15 })
    } else {
      setBrightness({ brightness: this.saved.level })
      setAutoBrightness({ autoBright: !!this.saved.auto })
    }
  },
  clear() {
    this.bar.setProperty(prop.VISIBLE, false)
    this.text(this.distance); this.text(this.road); this.text(this.trip)
  },
  lose() {
    if (this.state.lost) return
    this.state.lost = true
    this.dim(false)
    const d = this.state.last
    if (d) { this.image(NAMES.includes(d.maneuver) ? d.maneuver : 'straight', 'g_', false); this.clear() }
    this.text(this.status, 'Phone disconnected')
    this.buzz(VIBRATOR_SCENE_DURATION)
    if (d && d.sound) this.play('lost.mp3')
  },
  poll() {
    this.request({ method: 'NAV', params: { b: battery.getCurrent() } })
      .then((d) => {
        if (!this.state.alive) return
        if (!d || d.error) { this.text(this.status, 'Open Bip Nav'); return }
        this.state.seen = Date.now()
        this.state.lost = false
        this.show(d)
      })
      .catch(() => this.lose())
      .finally(() => {
        if (this.state.alive) this.state.timer = setTimeout(() => this.poll(), 1000)
      })
  },
  meters(d) {
    const m = /^([\d.]+)\s*(m|km)$/.exec(d.distance || '')
    return m ? Number(m[1]) * (m[2] === 'km' ? 1000 : 1) : null
  },
  show(d) {
    if (!d.active) {
      this.state.last = null; this.state.key = ''; this.state.start = 0
      this.dim(false); this.clear()
      this.image('straight', 'g_', false)
      this.text(this.status, 'No navigation')
      return
    }
    if (!this.state.start) { this.state.start = Date.now(); this.state.length = d.remaining }
    if (!this.state.length) this.state.length = d.remaining
    this.state.last = d
    const meters = this.meters(d)
    const level = meters === null ? 0 : meters <= d.second ? 2 : meters <= d.first ? 1 : 0
    const key = d.maneuver + '|' + d.road
    const changed = key !== this.state.key
    this.draw(d)
    if (changed || level > this.state.level) {
      if (d.sound) {
        this.play(d.maneuver === 'arrived' ? 'arrived.mp3' : d.maneuver.indexOf('right') >= 0 ? 'right.mp3' : 'turn.mp3')
      }
      this.buzz(d.maneuver === 'arrived' ? VIBRATOR_SCENE_DURATION : VIBRATOR_SCENE_SHORT_STRONG)
      if (d.sides && d.maneuver.indexOf('right') >= 0) {
        this.state.second = setTimeout(() => this.buzz(VIBRATOR_SCENE_SHORT_STRONG), 600)
      }
    }
    this.state.level = changed ? level : Math.max(level, this.state.level)
    this.state.key = key
    this.dim(!!d.saver && !d.stale && meters !== null && meters > d.first * 2)
  },
  draw(d) {
    const name = NAMES.includes(d.maneuver) ? d.maneuver : 'straight'
    if (d.stale) {
      this.image(name, 'g_', false); this.clear()
      this.text(this.status, 'No recent update')
      return
    }
    if (d.maneuver === 'arrived') {
      this.image('arrived', d.color || '', false); this.clear()
      this.text(this.distance, 'Arrived')
      this.text(this.road, [Math.round((Date.now() - this.state.start) / 60000) + ' min', this.state.length]
        .filter(Boolean).join('  '))
      this.text(this.status)
      return
    }
    const glance = this.state.glance === null ? d.glance : this.state.glance
    const meters = this.meters(d)
    const near = meters !== null && meters <= d.first
    this.image(name, near ? (d.color === 'y_' ? 'w_' : 'y_') : d.color || '', glance)
    this.distance.setProperty(prop.MORE, { ...box(glance ? 290 : 175, 64, glance ? 64 : 58),
      color: near ? 0xffc629 : 0xffffff, text: d.distance || '' })
    this.bar.setProperty(prop.VISIBLE, near && !glance)
    if (near) this.bar.setProperty(prop.MORE, { x: 30, y: 242,
      w: Math.max(8, Math.round(330 * meters / d.first)), h: 8, radius: 4, color: 0xffc629 })
    this.text(this.road, glance ? '' : (d.exit ? 'Exit ' + d.exit + '\n' : '') + shorten(d.road))
    this.text(this.trip, glance || !d.eta ? '' : 'ETA ' + d.eta)
    this.text(this.status, d.maneuver === 'rerouting' ? 'Rerouting'
      : glance ? '' : [d.left, d.remaining].filter(Boolean).join('  '))
  },
  play(file) {
    try {
      if (this.player) this.player.release()
      const player = create(id.PLAYER)
      this.player = player
      player.addEventListener(player.event.PREPARE, (ok) => { if (ok) player.start() })
      player.addEventListener(player.event.COMPLETE, () => player.stop())
      player.setSource(player.source.FILE, { file })
      player.prepare()
    } catch (e) {
      console.log('sound failed ' + e)
    }
  },
  buzz(mode) {
    vibrator.stop()
    vibrator.setMode(mode)
    vibrator.start()
  },
  onDestroy() {
    this.state.alive = false
    clearTimeout(this.state.timer)
    clearTimeout(this.state.second)
    clearTimeout(this.state.watchdog)
    this.dim(false)
    vibrator.stop()
    try { if (this.player) this.player.release() } catch (e) {}
    resetPageBrightTime()
    resetDropWristScreenOff()
  }
}))
