'use strict';

(() => {
    const vnFmt = new Intl.DateTimeFormat('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh',
        hour: '2-digit',
        minute: '2-digit',
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour12: false
    });

    function formatTimeVn(iso) {
        if (!iso) return '';
        const d = new Date(iso);
        if (Number.isNaN(d.getTime())) return '';
        const parts = {};
        vnFmt.formatToParts(d).forEach((p) => { parts[p.type] = p.value; });
        return `${parts.hour}:${parts.minute} ${parts.day}/${parts.month}/${parts.year}`;
    }

    function escapeHtml(s) {
        if (typeof esc === 'function') return esc(s);
        return String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    }

    function renderReviewRow(r) {
        const hidden = Boolean(r.bi_an);
        const statusHtml = hidden
            ? `<span class="badge badge-danger">Đã ẩn</span>
               ${r.ly_do_an ? `<div class="small muted mt-8">Lý do: ${escapeHtml(r.ly_do_an)}</div>` : ''}
               ${r.nguoi_kiem_duyet ? `<div class="small muted">${escapeHtml(r.nguoi_kiem_duyet)}${r.kiem_duyet_luc ? ' · ' + escapeHtml(formatTimeVn(r.kiem_duyet_luc)) : ''}</div>` : ''}`
            : `<span class="badge badge-success">Đang hiển thị</span>
               ${r.nguoi_kiem_duyet && r.kiem_duyet_luc ? `<div class="small muted mt-8">Hiện lại: ${escapeHtml(r.nguoi_kiem_duyet)} · ${escapeHtml(formatTimeVn(r.kiem_duyet_luc))}</div>` : ''}`;
        const actionHtml = hidden
            ? BO.button('unhide', 'Hiện lại', r.id, 'primary')
            : BO.button('hide', 'Ẩn', r.id, 'outline');

        return `<tr>
            <td><strong>${escapeHtml(r.ten_san_pham)}</strong></td>
            <td>${escapeHtml(r.ma_don)}</td>
            <td>${escapeHtml(r.khach_hang)}</td>
            <td><strong>${Number(r.so_sao)} / 5</strong></td>
            <td>${r.noi_dung ? `<span class="review-content">${escapeHtml(r.noi_dung)}</span>` : '<span class="muted">Không có nhận xét</span>'}</td>
            <td class="small muted">${escapeHtml(formatTimeVn(r.tao_luc))}</td>
            <td>${statusHtml}</td>
            <td>${actionHtml}</td>
        </tr>`;
    }

    function initShopReviews() {
        if (typeof BO === 'undefined' || !BO.app) return;
        const host = BO.app;
        let status = BO.params().get('trangThai') || '';
        let page = Number(BO.params().get('trang')) || 1;
        let seq = 0;

        host.innerHTML = `<div class="toolbar">
                <select class="select" name="trangThai" aria-label="Lọc trạng thái">
                    <option value="">Tất cả trạng thái</option>
                    <option value="hien">Đang hiển thị</option>
                    <option value="an">Đã ẩn</option>
                </select>
                <span class="spacer"></span>
                <span class="muted small" data-count></span>
            </div>
            <div class="card">
                <div class="table-wrap">
                    <table class="data-table">
                        <thead><tr>
                            <th>Sản phẩm</th>
                            <th>Mã đơn</th>
                            <th>Khách hàng</th>
                            <th>Số sao</th>
                            <th>Nội dung</th>
                            <th>Thời gian</th>
                            <th>Trạng thái</th>
                            <th>Thao tác</th>
                        </tr></thead>
                        <tbody></tbody>
                    </table>
                </div>
                <div class="pagination"></div>
            </div>`;

        const filterEl = host.querySelector('[name="trangThai"]');
        const bodyEl = host.querySelector('tbody');
        const pagerEl = host.querySelector('.pagination');
        const countEl = host.querySelector('[data-count]');
        filterEl.value = status;

        async function load() {
            const cur = ++seq;
            bodyEl.innerHTML = '<tr><td colspan="8" class="empty-state">Đang tải...</td></tr>';
            pagerEl.innerHTML = '';
            countEl.textContent = '';
            try {
                const q = new URLSearchParams({ trang: String(page), kichThuoc: '10' });
                if (status) q.set('trangThai', status);
                const data = await BO.get(`/api/quan-tri/danh-gia?${q.toString()}`);
                if (cur !== seq) return;
                const items = Array.isArray(data?.danh_gia) ? data.danh_gia : [];
                const meta = data?.meta || {};
                const total = Number(meta.tong || 0);
                const totalPages = Number(meta.tong_trang || 0);
                page = Number(meta.trang || page);
                countEl.textContent = `${total} đánh giá`;
                bodyEl.innerHTML = items.length
                    ? items.map(renderReviewRow).join('')
                    : '<tr><td colspan="8" class="empty-state">Không có đánh giá phù hợp.</td></tr>';
                renderPagination(pagerEl, page, totalPages, (next) => {
                    page = next;
                    BO.setParam('trang', page > 1 ? page : '');
                    load();
                });
            } catch (err) {
                if (cur !== seq) return;
                bodyEl.innerHTML = `<tr><td colspan="8" class="empty-state"><p role="alert">${escapeHtml(err.message)}</p><button class="btn btn-outline" type="button" data-retry>Thử lại</button></td></tr>`;
            }
        }

        filterEl.addEventListener('change', () => {
            status = filterEl.value;
            page = 1;
            BO.setParam('trangThai', status);
            BO.setParam('trang', '');
            load();
        });
        bodyEl.addEventListener('click', (e) => {
            if (e.target.closest('[data-retry]')) load();
        });

        BO.on(host, {
            hide: (id) => {
                BO.form('Ẩn đánh giá',
                    `<div class="field" data-field="ly_do">
                        <label for="f-ly_do">Lý do ẩn <span class="text-danger">*</span></label>
                        <textarea class="textarea" id="f-ly_do" name="ly_do" rows="3" maxlength="500" required placeholder="Nhập lý do ẩn đánh giá (tối đa 500 ký tự)"></textarea>
                        <small class="muted">Lý do hiển thị trong quản trị để lưu vết kiểm duyệt.</small>
                    </div>`,
                    async (values) => {
                        const reason = (values.ly_do || '').trim();
                        if (!reason) throw Object.assign(new Error('Vui lòng nhập lý do ẩn đánh giá.'), { status: 400, data: { field: 'ly_do' } });
                        if (reason.length > 500) throw Object.assign(new Error('Lý do ẩn đánh giá tối đa 500 ký tự.'), { status: 400, data: { field: 'ly_do' } });
                        await BO.send(`/api/quan-tri/danh-gia/${id}/an`, { ly_do: reason });
                        toast('Đã ẩn đánh giá');
                        await load();
                    }, { ok: 'Xác nhận ẩn', danger: true });
            },
            unhide: async (id) => {
                await BO.send(`/api/quan-tri/danh-gia/${id}/hien`, {});
                toast('Đã hiện lại đánh giá');
                await load();
            }
        });

        load();
    }

    if (typeof document !== 'undefined') {
        initShopReviews();
    }
    if (typeof module !== 'undefined' && module.exports) {
        module.exports = { formatTimeVn, renderReviewRow, initShopReviews };
    }
})();
