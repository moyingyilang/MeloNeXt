/**
 * 测试音源 —— 只用来验证「QuickJS 桥 + 播放链路」是否通畅。
 *
 * 它不解析任何真实平台：musicUrl 一律返回同一个公开示例音频（3 秒，CC0），
 * 所以**所有歌听起来都一样**，这是预期行为。
 *
 * 用法：设置 → 音源脚本 → 导入本文件 → 回搜索页随便点一首歌。
 * 如果能听到 3 秒的示例音频、进度条在走、封面出现，说明
 * 脚本沙箱、lx.request 桥、地址解析、ExoPlayer 这条链路全通。
 *
 * 想接真实平台，请换成你要用的音源脚本即可（格式完全一致）。
 *
 * @name 测试音源（3 秒示例音频）
 * @description 不解析真实平台，只返回固定示例音频，用于验证播放链路
 * @version 1.0.0
 * @author MeloNeXt
 * @homepage https://github.com/moyingyilang/MeloNeXt
 */

const { EVENT_NAMES, on, send } = globalThis.lx

const SAMPLE_AUDIO = 'https://download.samplelib.com/mp3/sample-3s.mp3'

const SAMPLE_LRC = `[ti:测试音源]
[ar:MeloNeXt]
[00:00.00]这是测试音源的歌词
[00:01.00]如果你看到这一行
[00:02.00]说明歌词链路也通了
[00:03.00]（示例音频到此结束）
`

const SAMPLE_PIC =
  'https://upload.wikimedia.org/wikipedia/commons/thumb/4/47/PNG_transparency_demonstration_1.png/280px-PNG_transparency_demonstration_1.png'

// 声明能力：五个平台的 key 都声明一遍，这样任何搜索结果都能被这个脚本接手
const sources = {}
for (const key of ['kw', 'kg', 'tx', 'wy', 'mg']) {
  sources[key] = {
    name: '测试音源',
    type: 'music',
    actions: ['musicUrl', 'lyric', 'pic'],
    qualitys: ['128k', '320k'],
  }
}

on(EVENT_NAMES.request, ({ action }) => {
  switch (action) {
    case 'musicUrl':
      return Promise.resolve(SAMPLE_AUDIO)
    case 'lyric':
      return Promise.resolve({ lyric: SAMPLE_LRC })
    case 'pic':
      return Promise.resolve(SAMPLE_PIC)
    default:
      return Promise.reject(new Error('不支持的行动: ' + action))
  }
})

send(EVENT_NAMES.inited, { sources })
