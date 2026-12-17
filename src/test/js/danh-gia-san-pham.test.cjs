const { test } = require('node:test');
const assert = require('node:assert/strict');
const guestReviews = require('../../main/resources/static/js/guest/danh-gia-san-pham.js');
const shopReviews = require('../../main/resources/static/js/shop-owner/danh-gia.js');

test('public review summary shows empty state instead of 0 score', () => {
    const empty = guestReviews.renderSummaryHtml({ diem_trung_binh: null, tong_danh_gia: 0 });
    assert.match(empty, /Chưa có đánh giá/);
    assert.doesNotMatch(empty, /0\.0 \/ 5/);

    const rated = guestReviews.renderSummaryHtml({ diem_trung_binh: 4.5, tong_danh_gia: 3 });
    assert.match(rated, /4\.5 \/ 5/);
    assert.match(rated, /3 đánh giá/);
});

test('public review timestamp uses Asia/Ho_Chi_Minh even when runtime TZ differs', () => {
    // 2026-12-16T06:10:21Z == 13:10:21 Asia/Ho_Chi_Minh (+7)
    assert.equal(guestReviews.formatTimeVn('2026-12-16T06:10:21.000000Z'), '13:10 16/12/2026');
});

test('public review list escapes HTML content to prevent XSS and hides contact PII', () => {
    const html = guestReviews.renderListHtml([{
        id: 1,
        nguoi_danh_gia: 'Khách <script>alert(1)</script>',
        so_sao: 5,
        noi_dung: '<img src=x onerror=alert(1)> Táo ngon',
        tao_luc: '2026-12-16T06:10:21Z'
    }]);
    assert.doesNotMatch(html, /<script>/);
    assert.doesNotMatch(html, /<img /);
    assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt;/);
    assert.match(html, /5 \/ 5 sao/);
});

test('shop owner table row escapes review content, displays moderation metadata, and chooses hide/unhide button', () => {
    global.BO = { button: (act, label, id) => `<button data-act="${act}" data-id="${id}">${label}</button>` };

    const visibleRow = shopReviews.renderReviewRow({
        id: 10,
        ten_san_pham: 'Xoài Cát',
        ma_don: 'DH-100',
        khach_hang: 'Trần B',
        so_sao: 4,
        noi_dung: '<b>Ngon</b>',
        tao_luc: '2026-12-16T06:10:21Z',
        bi_an: false
    });
    assert.match(visibleRow, /Đang hiển thị/);
    assert.match(visibleRow, /data-act="hide"/);
    assert.doesNotMatch(visibleRow, /<b>Ngon<\/b>/);

    const hiddenRow = shopReviews.renderReviewRow({
        id: 11,
        ten_san_pham: 'Cam Sành',
        ma_don: 'DH-101',
        khach_hang: 'Lê C',
        so_sao: 1,
        noi_dung: 'Quá tệ',
        tao_luc: '2026-12-16T06:10:21Z',
        bi_an: true,
        ly_do_an: 'Spam <script>',
        nguoi_kiem_duyet: 'Chủ Shop',
        kiem_duyet_luc: '2026-12-16T07:00:00Z'
    });
    assert.match(hiddenRow, /Đã ẩn/);
    assert.match(hiddenRow, /data-act="unhide"/);
    assert.match(hiddenRow, /Spam &lt;script&gt;/);
    assert.match(hiddenRow, /14:00 16\/12\/2026/);
    delete global.BO;
});
