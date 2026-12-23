import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import test from 'node:test'

const resource = path => readFileSync(new URL('../main/resources/' + path, import.meta.url), 'utf8')
const Y = new Function(resource('static/s/yjs.js') + '\nreturn Y')()
const script = resource('share/view.html').split('<script>')[1].split('</script>')[0]
const render = new Function('window', 'document', resource('static/s/project-note.js') + '\n;' + script)
const publicAssetBase = '/api/publish-assets/public/workspace/view/'
const assetBase = '/s/workspace/view/asset/'
const uuid = i => '11111111-1111-1111-1111-' + String(i).padStart(12, '0')

function documentPage(nodes, payload, mounted, texts = {}, review = false) {
  const doc = new Y.Doc()
  const blocks = new Y.Map()
  const children = new Y.Map()
  function add(parent, nodes) {
    const key = `children-${parent}`
    children.set(key, Y.Array.from(nodes.map(([id]) => id)))
    for (const [id, type, data = {}, kids = []] of nodes) {
      blocks.set(id, new Y.Map([['ty', type], ['children', `children-${id}`], ['data', JSON.stringify(data)]]))
      if (kids.length) add(id, kids)
    }
  }
  blocks.set('root', new Y.Map([['children', 'children-root']]))
  add('root', nodes)
  doc.getMap('data').set('document', new Y.Map([
    ['page_id', 'root'], ['blocks', blocks],
    ['meta', new Y.Map([['children_map', children], ['text_map', new Y.Map(Object.entries(texts))]])],
  ]))
  const blobB64 = Buffer.from(Y.encodeStateAsUpdate(doc)).toString('base64')
  if (review) {
    const window = {}
    new Function('window', resource('static/s/project-note.js'))(window)
    return window.ponyProjectNote(Y, { ...payload, blobB64, publicAssetBase }, [], new Map(), true)
  }
  return renderPage({ ...payload, blobB64 }, mounted)
}

function page(files, pictures = []) {
  const raw = { url: 'https://private.example/secret', name: 'local.txt', id: uuid(777) }
  return documentPage([['gallery', 'multi_image', raw], ...Object.keys(files).map(id => [id, 'file', raw])], {
    assetBlocks: JSON.stringify(files),
    auditedImages: JSON.stringify({ blocks: { gallery: pictures.map((_, i) => i) }, pictures }),
  })
}

test('moderators can inspect link-only notes, rich link targets and text beyond the audit limit', () => {
  const url = 'https://unreachable.example/path?x=1#title'
  const preview = nodes => documentPage(nodes, { unverifiedHosts: '["unreachable.example"]' }, [], {}, true)
  const [link] = preview([['l', 'bookmark', { url }]])
  assert.equal(link.data.delta[0].insert, url)
  const [body] = preview([['p', 'paragraph', { delta: [
    { insert: '来源', attributes: { href: url } }, { insert: '文'.repeat(9000) },
    { insert: '末尾', attributes: { href: 'javascript:bad' } }
  ] }]])
  assert.equal(body.data.delta[0].attributes.href, url)
  assert.equal(body.data.delta.map(op => op.insert).join(''), '来源' + '文'.repeat(9000) + '末尾')
  assert.equal(body.data.delta[2].attributes, undefined)
})
test('only external websites require confirmation, preserving queries and SPA routes', () => {
  const external = 'https://notes.example.other.org/a?x=1&y=2#/page'
  const links = [external, '/s/local', '#section', 'https://notes.example/a', 'mailto:a@example.org',
    'https://notes.example@other.org/', '//other.org/', 'javascript:bad']
  const [node] = documentPage([['p', 'paragraph', { delta: links.map(href => ({ insert: '链接', attributes: { href } })) }]], {})
  assert.deepEqual(node.data.delta.map(op => op.attributes?.href), [
    '/s/leave.html#' + encodeURIComponent(external), ...links.slice(1, 5), undefined, undefined, undefined,
  ])
})

test('skipped hosts get a warning and embeds expose only a plain link', () => {
  const url = 'https://blog.csdn.net/user/article/details/42'
  const nodes = documentPage([
    ['embed', 'link_preview', { url, preview_type: 'embed', image: 'https://example.org/private.png' }],
    ['plain', 'paragraph', { delta: [{ insert: '来源', attributes: { href: url } }] }],
    ['similar', 'paragraph', { delta: [{ insert: '其他', attributes: { href: url.replace('.net', '.net.example.org') } }] }],
  ], { unverifiedHosts: JSON.stringify(['blog.csdn.net']) })
  const href = '/s/leave.html?unverified=1#' + encodeURIComponent(url)
  assert.deepEqual(nodes[0].data, { delta: [{ insert: url, attributes: { href } }] })
  assert.equal(nodes[1].data.delta[0].attributes.href, href)
  assert.match(nodes[2].data.delta[0].attributes.href, /^\/s\/leave\.html#/)
})

function startPage(data) {
  const elements = {}
  function element(id) {
    return elements[id] ||= { dataset: {}, style: {}, classList: { remove() {} }, children: [], append(item) { this.children.push(item) },
      prepend(item) { this.children.unshift(item) }, showModal() { this.open = true },
      remove() { this.removed = true }, replaceChildren(...items) { this.children = items } }
  }
  element('payload').textContent = JSON.stringify({ ok: true, publicAssetBase, assetBase, ...data })
  const window = { Y, downloads: [], addEventListener() {}, setTimeout() {}, clearTimeout() {}, location: { origin: 'https://notes.example', reload() { window.reloaded = true } } }
  render(window, {
    getElementById: element, querySelector: element,
    createElement: tag => ({ ...element(Symbol()), tag, setAttribute(key, value) { this[key] = value },
      click() { window.downloads.push(this) } }),
    body: element('document-body'),
    head: { append(script) { window.loaded = script.src } }, title: '发布测试',
  })
  return { window, element }
}

function renderPage(data, mounted = []) {
  const { window, element } = startPage(data)
  assert.equal(window.loaded, '/s/grid-editor/v2/flutter_bootstrap.js')
  const views = []
  const app = { addView({ hostElement, initialData }) {
    assert.equal(hostElement, element('reader-host'))
    views.push(JSON.parse(initialData))
    return 0
  } }
  window.ponyShareGridMount(app)
  window.ponyShareGridMount(app)
  assert.equal(views.length, 1)
  assert.equal(views[0].page_title, '发布测试')
  assert.equal(views[0].document.type, 'page')
  window.ponyShareGridRendered(1)
  assert.ok(!element('loading').removed)
  window.ponyShareGridRendered(0)
  assert.ok(element('loading').removed)
  assert.equal(element('body').dataset.gridRenderer, 'flutter')
  const { children } = views[0].document
  for (const node of children) if (node.type === 'published_embed') mounted.push(node.data.snapshot)
  return children
}

test('denied notes never mount and a failed engine offers reload', () => {
  const denied = startPage({ ok: false, title: '已撤回' })
  assert.equal(denied.window.loaded, undefined)
  assert.equal(denied.element('.state h1').textContent, '已撤回')
  const { window, element } = startPage({ database: '{"views":[]}' })
  window.ponyShareLoadFailed()
  window.ponyShareGridMount({ addView: assert.fail })
  assert.equal(element('body').dataset.gridRenderer, undefined)
  element('.state').children[0].onclick()
  assert.ok(window.reloaded)
})

test('gallery reuses the prefetched neighbor and stops at the last image', () => {
  const media = [[1, 2, 3, 4].map(i => ({ id: uuid(i), kind: 'image', format: 'png' }))]
  const { window, element } = startPage({ database: JSON.stringify(view('图库', 1, [{ cells: ['图片'], media }])) })
  window.ponyShareOpenAsset(publicAssetBase + uuid(2), true)
  const slides = element('viewer-stage').children
  assert.deepEqual(slides.map(s => s.children[0].src).sort(), [1, 2, 3].map(i => publicAssetBase + uuid(i)))
  const neighbor = slides.find(s => s.children[0].src === publicAssetBase + uuid(3))
  element('viewer-next').onclick()
  assert.equal(neighbor.ariaHidden, 'false')
  element('viewer-next').onclick()
  assert.equal(element('viewer-position').textContent, '4 / 4')
  assert.ok(element('viewer-next').disabled)
})
test('only published attachments can play inline or download directly', () => {
  const { window, element } = startPage({ database: JSON.stringify(view('附件', 1, [{ cells: ['文件'],
    media: [[
      { id: uuid(1), kind: 'other', name: '文件.zip' },
      { id: uuid(2), kind: 'image', format: 'png', name: '图片.png' },
      { id: uuid(3), kind: 'audio', format: 'flac', name: '音乐.flac' },
      { id: uuid(4), kind: 'video', format: 'mp4', name: '影片.mp4' },
    ]] }])) })
  const host = element('media-host')
  window.ponyShareMediaPreview(host, 'https://private.example')
  window.ponyShareMediaPreview(host, publicAssetBase + uuid(1))
  window.ponyShareOpenAsset('https://private.example', false)
  assert.deepEqual(host.children, [])
  assert.deepEqual(window.downloads, [])
  for (const [index, tag, name] of [[3, 'audio', '音乐.flac'], [4, 'video', '影片.mp4']]) {
    const url = publicAssetBase + uuid(index)
    window.ponyShareMediaPreview(host, url)
    const [player] = host.children
    assert.equal(player.tag, tag)
    assert.equal(player.src, url)
    assert.equal(player.preload, 'none')
    assert.equal(player.controls, true)
    assert.equal(player['aria-label'], name)
    player.onerror()
    assert.match(host.children[0].textContent, /请下载/)
    host.replaceChildren()
  }
  for (const index of [1, 2, 3, 4]) window.ponyShareOpenAsset(publicAssetBase + uuid(index), false)
  assert.deepEqual(window.downloads.map(link => [link.href, link.download, link.removed]),
    ['文件.zip', '图片.png', '音乐.flac', '影片.mp4'].map((name, i) => [publicAssetBase + uuid(i + 1), name, true]))
  assert.ok(!element('image-viewer').open)
})

test('file blocks project only audited descriptors', () => {
  const result = page({
    movie: { id: uuid(1), kind: 'video', format: 'webm', name: '电影.webm' },
    song: { id: uuid(2), kind: 'audio', format: 'm4a', name: '音乐.m4a' },
    image: { id: uuid(3), kind: 'image', format: 'png', name: 'A&B.png' },
    zip: { id: uuid(4), kind: 'other', format: 'zip', name: '资料.zip' },
    exe: { id: uuid(5), kind: 'other', format: 'exe', name: '../secret.exe' },
    bad: { id: '../secret', kind: 'video', format: 'mp4' },
  }, [uuid(6), 'https://private.example/secret'])
  const files = result.filter(node => node.data.snapshot?.layout === 'attachment').map(node => node.data.snapshot.asset)
  assert.deepEqual(files.map(file => file.kind), ['video', 'audio', 'image', 'other', 'other'])
  assert.equal(files[2].name, 'A&B.png')
  assert.equal(files[4].name, '附件.exe')
  assert.equal(files[0].url, publicAssetBase + uuid(1))
  assert.doesNotMatch(JSON.stringify(result), /secret|private\.example|local\.txt|000000000777|审核/)
})

test('legacy inline pictures and file endpoints still render', () => {
  const result = page({ old: { id: uuid(7), format: 'mp4' } }, ['data:image/png;base64,AAAA'])
  assert.equal(result[0].data.snapshot.photos[0].url, 'data:image/png;base64,AAAA')
  assert.equal(result[1].data.snapshot.asset.url, assetBase + uuid(7))
})

test('the page accepts 100 images and 50 files, without fetching beyond those limits', () => {
  const files = Array.from({ length: 51 }, (_, i) => ({ id: uuid(i), kind: 'text_file', format: 'txt', name: `${i}.txt` }))
  const result = page(files, Array.from({ length: 101 }, (_, i) => uuid(i + 100)))
  assert.equal(result[0].data.snapshot.photos.length, 100)
  assert.equal(result.filter(node => node.data.snapshot?.layout === 'attachment').length, 50)
  assert.doesNotMatch(JSON.stringify(result), new RegExp(uuid(50) + '|' + uuid(200)))
  files[50] = { id: uuid(51), kind: 'image', format: 'jpeg', name: '普通附件.jpeg' }
  assert.match(JSON.stringify(page(files)), /普通附件\.jpeg/)
})

const paragraph = (id, text) => [id, 'paragraph', { delta: [{ insert: text }] }]
const fields = ['名称', '附件']
const view = (name, layout, rows, extra) => ({ views: [{ name, layout, fields, rows, ...extra }] })

test('standalone database grids preserve legacy cells and use only public URLs for projected attachments', () => {
  const legacy = renderPage({ database: JSON.stringify(view('旧网格', 1, [{ cells: ['旧记录', '<旧值>'] }])) })
  assert.deepEqual(legacy[0].data.snapshot.rows[0].cells, ['旧记录', '<旧值>'])
  const mounted = []
  const result = renderPage({ database: JSON.stringify(view('网格', 1, [{
    cells: ['<值>', '可读字段'],
    media: [null, [
      { id: uuid(8), kind: 'video', format: 'mp4', name: 'A&B.mp4' },
      { id: '../secret', kind: 'image', format: 'png' },
      { id: uuid(9), format: 'mp4' },
    ]],
  }], { widths: [160, '5px;background:url(/secret)'] })) }, mounted)
  assert.deepEqual(mounted[0].widths, [160, null])
  assert.deepEqual(mounted[0].rows[0].cells, ['<值>', '可读字段'])
  assert.doesNotMatch(JSON.stringify(result), /secret|000000000009/)
  assert.deepEqual(mounted[0].rows[0].media['1'], [{ url: publicAssetBase + uuid(8), kind: 'video', name: 'A&B.mp4' }])
})

test('document database projections appear in block order, including linked page blocks', () => {
  const raw = { view_id: 'private-view', url: 'https://private.example/path' }
  const databases = {
    grid: view('文档网格', 1, [{ cells: ['网格记录'] }]),
    board: view('文档看板', 2, [{ cells: ['看板记录'], group: '进行中' }], { groups: ['空分组', '进行中'] }),
    calendar: view('文档日历', 3, [
      { cells: ['闰日记录'], date: '2024-02-29' }, { cells: ['无效日记录'], date: '2025-02-29' },
    ]),
    gallery: view('文档图库', 1, [{ cells: ['图库记录'], cover: { id: uuid(10), kind: 'image', format: 'png' } }, {
      cells: ['无封面'], cover: { id: uuid(11), kind: 'image', format: 'svg' },
    }], { gallery: true }),
    linked: view('文档链接视图', 1, [{ cells: ['链接记录'] }]),
    empty: view('空视图', 2, [], { groups: ['空列甲', '空列乙'] }),
    missing: view('无记录网格', 1, []),
    'private-view': view('不应使用引用 ID', 1, [{ cells: ['不应披露的记录'] }]),
  }
  const mounted = []
  const result = documentPage([
    paragraph('before', '前文'), ['grid', 'grid', raw], ['board', 'board', raw], ['calendar', 'calendar', raw],
    ['gallery', 'grid', raw], ['linked', 'page', raw], ['empty', 'board', raw], ['missing', 'grid', raw],
    ['unprojected', 'page', raw], ['unprojected-grid', 'grid', raw], paragraph('after', '后文'),
  ], { auditedDatabases: JSON.stringify(databases) }, mounted)
  assert.match(JSON.stringify(result), /前文[\s\S]*文档网格[\s\S]*文档看板[\s\S]*文档日历[\s\S]*文档图库[\s\S]*文档链接视图[\s\S]*后文/)
  assert.deepEqual(mounted.map(view => view.layout), [1, 2, 3, 1, 1, 2, 1])
  assert.deepEqual(mounted[1].groups, ['空分组', '进行中'])
  assert.equal(mounted[2].rows[0].date, '2024-02-29')
  assert.equal(mounted[3].rows[0].cover.url, publicAssetBase + uuid(10))
  assert.equal(mounted[3].rows[1].cover, null)
  assert.equal(mounted[3].gallery, true)
  assert.deepEqual(mounted[5].groups, ['空列甲', '空列乙'])
  assert.deepEqual(mounted[6].rows, [])
  assert.match(JSON.stringify(result), /子页面（未包含在本次分享内）/)
  assert.doesNotMatch(JSON.stringify(result), /不应|private|000000000011/)
})

test('calendar spans and date column survive projection', () => {
  const result = renderPage({ database: JSON.stringify(view('日历', 3, [
    { cells: ['吃饺子', 'duplicate date'], date: '2026-12-22' },
    { cells: ['跨年', ''], date: '2026-12-31', end_date: '2027-01-02' },
  ], { date_index: 1 })) })
  const calendar = result[0].data.snapshot
  assert.equal(calendar.date_index, 1)
  assert.equal(calendar.rows[1].end_date, '2027-01-02')
})
test('public cards keep distinct same-name groups and a reordered primary field', () => {
  const mounted = []
  renderPage({ database: JSON.stringify(view('进度', 2, [
    { group_id: 'b', group: '同名', cells: ['第二列', '记录乙'] },
    { group_id: 'a', group: '同名', cells: ['第一列', '记录甲'] },
  ], { groups: ['同名', '同名'], group_ids: ['a', 'b'], primary_index: 1 })) }, mounted)
  assert.equal(mounted[0].primary_index, 1)
  assert.deepEqual(mounted[0].rows.map(row => row.group_id), ['b', 'a'])
})
test('simple tables preserve Yjs row, cell and text order with safe client styles', () => {
  const mounted = []
  const result = documentPage([['table', 'simple_table', {
    enable_header_row: true, enable_header_column: true,
    column_colors: { 0: 'appflowy_them_color_tint3', 1: 'red;background:url(/private)' },
    row_colors: { 1: '0x80aabbcc' }, column_text_colors: { 1: '#123456' }, column_aligns: { 1: 'center' },
  }, [
    ['row-z', 'simple_table_row', {}, [
      ['cell-z', 'simple_table_cell', {}, [paragraph('a', '头 <甲>')]],
      ['cell-a', 'simple_table_cell', {}, [paragraph('b', '头乙')]],
    ]],
    ['row-a', 'simple_table_row', {}, [
      ['cell-c', 'simple_table_cell', {}, [paragraph('c', '行标题')]],
      ['cell-d', 'simple_table_cell', {}, [paragraph('d', '上'), paragraph('e', '下'), ['media', 'file']]],
    ]],
  ]]], { assetBlocks: JSON.stringify({ media: { id: uuid(1), kind: 'file' } }) }, mounted)
  assert.equal(mounted[0].layout, 'simple_table')
  assert.equal(mounted[0].rows[0][0].runs.map(run => run.text).join(''), '头 <甲>')
  assert.equal(mounted[0].rows[1][1].runs.map(run => run.text).join(''), '上\n下')
  const cell = mounted[0].rows[1][1]
  assert.equal(cell.background, '#aabbcc80')
  assert.equal(cell.color, '#123456')
  assert.equal(cell.align, 'center')
  assert.equal(cell.assets[0].url, publicAssetBase + uuid(1))
  assert.equal(mounted[0].rows[0][0].header, true)
  assert.doesNotMatch(JSON.stringify(result), /private/)
})

test('photo galleries keep their browser and grid layouts and never use private image references', () => {
  const raw = [{ url: 'https://private.example/secret' }]
  const mounted = []
  const result = documentPage([
    ['carousel', 'multi_image', { layout: 0, images: raw }],
    ['grid', 'multi_image', { layout: 1, images: raw }],
    ['empty', 'multi_image', { layout: 0, images: [] }],
  ], { auditedImages: JSON.stringify({ blocks: { carousel: [1, 0], grid: [0, 2] }, pictures: [uuid(12), uuid(13), 'https://private.example/secret'] }) }, mounted)
  assert.match(JSON.stringify(result), /图片库暂无图片/)
  assert.deepEqual(mounted.map(view => view.gallery_layout), [0, 1])
  assert.deepEqual(mounted[0].photos.map(photo => photo.url), [publicAssetBase + uuid(13), publicAssetBase + uuid(12)])
  assert.deepEqual(mounted[1].photos.map(photo => photo.url), [publicAssetBase + uuid(12)])
  assert.doesNotMatch(JSON.stringify(result), /private|secret/)
})

test('toggle lists retain nested headings, initial visibility and body text', () => {
  const [list] = documentPage([
    ['list', 'toggle_list', { level: 0 }, [
      ['heading', 'toggle_list', { level: 3, collapsed: true }, [['child', 'paragraph']]],
    ]],
  ], {}, [], { list: '列表', heading: '标题', child: '11' })
  assert.equal(list.type, 'toggle_list')
  assert.deepEqual(list.data, { collapsed: false, delta: [{ insert: '列表' }] })
  const [heading] = list.children
  assert.equal(heading.type, 'toggle_list')
  assert.deepEqual(heading.data, { collapsed: true, level: 3, delta: [{ insert: '标题' }] })
  assert.equal(heading.children[0].data.delta[0].insert, '11')
})

test('rich text, legacy markdown, literal code and nested lists stay in editor order', () => {
  const text = new Y.Text()
  text.insert(0, '链接', { bold: true, href: 'https://example.org', private: 'hidden' })
  const result = documentPage([
    ['title', 'heading', { level: 2 }],
    ['todo', 'todo_list', { checked: true }, [['item', 'bulleted_list']]],
    ['code', 'code', { language: 'js' }],
    ['callout', 'callout', { delta: [{ insert: '提示', attributes: { underline: true, href: 'javascript:bad',
      font_color: 'appflowy_them_color_tint3', bg_color: '0x80aabbcc' } }] }],
  ], {}, [], { title: text, item: '**项目** ![图](https://private.example)', code: '**literal**' })
  assert.deepEqual(result[0].data, { level: 2, delta: [{ insert: '链接', attributes: { bold: true, href: '/s/leave.html#https%3A%2F%2Fexample.org%2F' } }] })
  assert.equal(result[1].data.checked, true)
  assert.equal(result[1].children[0].data.delta[0].attributes.bold, true)
  assert.equal(result[2].data.snapshot.delta[0].insert, '**literal**')
  assert.deepEqual(result[3].data.snapshot.delta[0].attributes, {
    underline: true, font_color: '#ffe7ee', bg_color: '#80aabbcc',
  })
  assert.doesNotMatch(JSON.stringify(result), /private|javascript|hidden/)
})
