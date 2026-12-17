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

    function renderSummaryHtml(data) {
        const total = Number(data?.tong_danh_gia || 0);
        if (!total || data?.diem_trung_binh == null) {
            return '<div class="empty-state"><p class="m-0">Chưa có đánh giá</p></div>';
        }
        const score = Number(data.diem_trung_binh).toFixed(1);
        return `<div class="review-summary">
            <div class="review-score-box">
                <div class="review-score">${escapeHtml(score)} / 5</div>
                <div class="small muted">${total} đánh giá</div>
            </div>
            <div>
                <strong>Điểm trung bình ${escapeHtml(score)} / 5 sao</strong>
                <div class="small muted">Tính trên ${total} đánh giá đang hiển thị.</div>
            </div>
        </div>`;
    }

    function renderListHtml(items) {
        if (!Array.isArray(items) || !items.length) return '';
        return `<div class="review-list">${items.map((r) => `<article class="review-item">
            <div class="review-item-head">
                <div><strong>${escapeHtml(r.nguoi_danh_gia || 'Khách hàng')}</strong> <span class="badge badge-success">${Number(r.so_sao)} / 5 sao</span></div>
                <span class="small muted">${escapeHtml(formatTimeVn(r.tao_luc))}</span>
            </div>
            ${r.noi_dung ? `<p class="review-content">${escapeHtml(r.noi_dung)}</p>` : '<p class="small muted mt-8 m-0">Không có nhận xét.</p>'}
        </article>`).join('')}</div>`;
    }

    async function initProductReviews() {
        if (typeof document === 'undefined') return;
        const body = document.body;
        if (!body || body.dataset.page !== 'product-detail') return;
        const productId = Number(body.dataset.productId);
        const summaryEl = document.getElementById('productReviewsSummary');
        const listEl = document.getElementById('productReviewsList');
        const pagerEl = document.getElementById('productReviewsPager');
        if (!productId || !summaryEl || !listEl) return;

        let seq = 0;
        async function loadPage(page = 1) {
            const cur = ++seq;
            summaryEl.innerHTML = '<div class="muted small">Đang tải đánh giá...</div>';
            listEl.innerHTML = '';
            if (pagerEl) pagerEl.innerHTML = '';
            try {
                const res = await fetch(`/api/san-pham/${productId}/danh-gia?trang=${page}`, {
                    headers: { Accept: 'application/json' }
                });
                const data = res.headers.get('Content-Type')?.includes('json') ? await res.json() : null;
                if (cur !== seq) return;
                if (!res.ok || !data) throw new Error(data?.message || 'Không tải được đánh giá sản phẩm.');

                summaryEl.innerHTML = renderSummaryHtml(data);
                listEl.innerHTML = renderListHtml(data.danh_gia);
                const meta = data.meta || {};
                if (typeof renderPagination === 'function' && pagerEl) {
                    renderPagination(pagerEl, Number(meta.trang || page), Number(meta.tong_trang || 0), (p) => loadPage(p));
                }
            } catch (err) {
                if (cur !== seq) return;
                summaryEl.innerHTML = `<div class="callout danger" role="alert">${escapeHtml(err.message || 'Không tải được đánh giá.')}</div>`;
            }
        }

        await loadPage(1);
    }

    if (typeof document !== 'undefined') {
        initProductReviews();
    }
    if (typeof module !== 'undefined' && module.exports) {
        module.exports = { formatTimeVn, renderSummaryHtml, renderListHtml, initProductReviews };
    }
})();
