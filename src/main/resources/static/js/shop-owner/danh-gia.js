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

    const icon = (name) => `<svg class="ui-icon" viewBox="0 0 24 24" aria-hidden="true" focusable="false"><use href="/images/ui/admin-icons.svg#${name}"></use></svg>`;

    function initials(name) {
        const parts = String(name ?? '').trim().split(/\s+/).filter(Boolean);
        if (!parts.length) return 'KH';
        if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
        return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
    }

    function escapeHtml(s) {
        if (typeof esc === 'function') return esc(s);
        return String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
    }

    function renderReviewRow(r) {
        const hidden = Boolean(r.bi_an);
        const statusHtml = hidden
            ? `<span class="badge badge-danger">Đã ẩn</span>
               ${r.ly_do_an ? `<div class="small muted review-mod-note">Lý do: ${escapeHtml(r.ly_do_an)}</div>` : ''}
               ${r.nguoi_kiem_duyet ? `<div class="small muted">${escapeHtml(r.nguoi_kiem_duyet)}${r.kiem_duyet_luc ? ' · ' + escapeHtml(formatTimeVn(r.kiem_duyet_luc)) : ''}</div>` : ''}`
            : `<span class="badge badge-success">Đang hiển thị</span>
               ${r.nguoi_kiem_duyet && r.kiem_duyet_luc ? `<div class="small muted review-mod-note">Hiện lại: ${escapeHtml(r.nguoi_kiem_duyet)} · ${escapeHtml(formatTimeVn(r.kiem_duyet_luc))}</div>` : ''}`;
        const actionHtml = hidden
            ? BO.button('unhide', 'Hiện lại', r.id, 'primary')
            : BO.button('hide', 'Ẩn', r.id, 'outline');

        return `<tr>
            <td><strong>${escapeHtml(r.ten_san_pham)}</strong></td>
            <td><span class="review-order-code">${escapeHtml(r.ma_don)}</span></td>
            <td><div class="review-customer-cell"><span class="delivery-avatar" aria-hidden="true">${escapeHtml(initials(r.khach_hang))}</span><span>${escapeHtml(r.khach_hang)}</span></div></td>
            <td><span class="review-rating-pill">${icon('star')}<strong>${Number(r.so_sao)} / 5</strong></span></td>
            <td>${r.noi_dung ? `<span class="review-content">${escapeHtml(r.noi_dung)}</span>` : '<span class="muted">Không có nhận xét</span>'}</td>
            <td class="small muted review-time-col">${escapeHtml(formatTimeVn(r.tao_luc))}</td>
            <td>${statusHtml}</td>
            <td>${actionHtml}</td>
        </tr>`;
    }

    function initShopReviews() {
        if (typeof BO === 'undefined' || !BO.app) return;
        const host = BO.app;
        host.closest?.('.admin-content')?.classList?.add('review-admin-page');
        let status = BO.params().get('trangThai') || '';
        let page = Number(BO.params().get('trang')) || 1;
        let seq = 0;

        if (BO.actions) {
            BO.actions.innerHTML = `<button class="btn btn-outline" type="button" data-review-reload>${icon('refresh')}Tải lại</button>`;
        }

        const TABS = [
            ['', 'Tất cả trạng thái'],
            ['hien', 'Đang hiển thị'],
            ['an', 'Đã ẩn']
        ];

        host.innerHTML = `<div class="review-tabs" role="tablist" aria-label="Trạng thái đánh giá">
                ${TABS.map(([val, text]) => `<button type="button" class="${val === status ? 'active' : ''}" data-status-tab="${val}" aria-selected="${val === status}">${text}</button>`).join('')}
            </div>
            <div class="card review-panel">
                <div class="toolbar">
                    <select class="select" name="trangThai" aria-label="Lọc trạng thái">
                        <option value="">Tất cả trạng thái</option>
                        <option value="hien">Đang hiển thị</option>
                        <option value="an">Đã ẩn</option>
                    </select>
                    <span class="spacer"></span>
                    <span class="muted small" data-count></span>
                </div>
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
        const tabEls = Array.from(host.querySelectorAll('[data-status-tab]'));
        filterEl.value = status;

        function syncFilterUi() {
            filterEl.value = status;
            tabEls.forEach((btn) => {
                const active = btn.dataset.statusTab === status;
                btn.classList.toggle('active', active);
                btn.setAttribute('aria-selected', String(active));
            });
        }

        async function load() {
            const cur = ++seq;
            bodyEl.innerHTML = '<tr><td colspan="8" class="empty-state">Đang tải đánh giá...</td></tr>';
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
                countEl.textContent = totalPages > 1 ? `${total} đánh giá · Trang ${page}/${totalPages}` : `${total} đánh giá`;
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
                bodyEl.innerHTML = `<tr><td colspan="8" class="empty-state"><p class="text-danger" role="alert">${escapeHtml(err.message)}</p><button class="btn btn-outline mt-16" type="button" data-retry>Thử lại</button></td></tr>`;
            }
        }

        function applyStatus(nextStatus) {
            status = nextStatus;
            page = 1;
            syncFilterUi();
            BO.setParam('trangThai', status);
            BO.setParam('trang', '');
            load();
        }

        filterEl.addEventListener('change', () => applyStatus(filterEl.value));
        host.addEventListener('click', (e) => {
            const tab = e.target.closest('[data-status-tab]');
            if (tab) applyStatus(tab.dataset.statusTab);
        });
        BO.actions?.addEventListener('click', (e) => {
            if (e.target.closest('[data-review-reload]')) load();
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
