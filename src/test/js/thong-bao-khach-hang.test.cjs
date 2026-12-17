const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const notice = {
    id: 12, loai: 'order_status', tieu_de: 'Đơn <mới>', ngay_tao: '2026-12-17T01:00:00Z',
    noi_dung: 'Giao hàng <img>', du_lieu: '{"order_id":52}', da_doc: false
};

async function open(page, item = notice) {
    const sent = [], count = { closest: () => true }, root = { addEventListener() {} };
    let init;
    const context = {
        location: { pathname: '/thong-bao', search: '?id=12' }, URLSearchParams,
        document: { body: { dataset: { page } }, addEventListener(type, fn) { init = fn; }, getElementById() {} },
        $: key => ['.notification-list', '#notificationDetail'].includes(key) ? root : null,
        $$: () => [count],
        esc: value => String(value).replaceAll('<', '&lt;'),
        fetch: async url => {
            sent.push(url);
            const data = url.endsWith('so-chua-doc') ? { so_chua_doc: page === 'notifications' ? 120 : 0 }
                : url.endsWith('/12') ? item : [item];
            return {ok: true, json: async () => data, headers: {get: () => 'application/json'}};
        },
        postJson: async (url, body, method) => sent.push(method + ' ' + url)
    };
    vm.runInNewContext(fs.readFileSync('src/main/resources/static/js/shared/thong-bao.js', 'utf8'), context);
    await init();
    await new Promise(resolve => setImmediate(resolve));
    return { html: root.innerHTML, sent, count };
}

test('Chuông giới hạn số lớn, bản xem trước mở đúng thông báo và đơn hàng', async () => {
    const { html, count } = await open('notifications');
    assert.equal(count.textContent, '99+');
    assert.equal(count.hidden, false);
    assert.match(html, /href="\/thong-bao\/chi-tiet\?id=12"/);
    assert.match(html, /href="\/don-hang-cua-toi\?id=52"/);
    assert.match(html, /data-mark-read="12"/);
    assert.match(html, /Đơn &lt;mới>/);
    assert.doesNotMatch(html, /<img>/);
});

test('Mở chi tiết đánh dấu đã đọc trước khi cập nhật chuông, liên kết đúng khiếu nại', async () => {
    const { html, sent, count } = await open('notification-detail', {...notice, du_lieu: '{"complaint_id":8}'});
    assert.deepEqual(sent, ['/api/thong-bao/12', 'PATCH /api/thong-bao/12/da-doc', '/api/thong-bao/so-chua-doc']);
    assert.equal(count.hidden, true);
    assert.match(html, /href="\/khieu-nai\?id=8">Xem khiếu nại/);
    assert.match(html, /Giao hàng &lt;img>/);
});

test('Thông báo đã đọc không ghi lại và không hiện nút khi thiếu liên kết', async () => {
    const { html, sent } = await open('notification-detail', {...notice, da_doc: true, du_lieu: null});
    assert.deepEqual(sent, ['/api/thong-bao/12', '/api/thong-bao/so-chua-doc']);
    assert.doesNotMatch(html, /<a /);
});
