'use strict';

/* Hộp thông báo dùng chung cho mọi actor (khách, admin, chủ shop, nhân viên kho, giao hàng). */
(() => {
    const LOAI = {
        order_status: ['Đơn hàng', 'info'],
        promotion: ['Khuyến mãi', 'success'],
        stock_alert: ['Kho hàng', 'warning'],
        system: ['Hệ thống', '']
    };

    const fmtWhen = (d) => (d ? new Date(d).toLocaleString('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric'
    }) : '');

    function parsePayload(raw) {
        try { return raw ? JSON.parse(raw) : null; } catch { return null; }
    }

    function targetLink(payload) {
        if (payload?.complaint_id) {
            if (location.pathname.startsWith('/shop-owner/')) return `/shop-owner/khieu-nai?id=${encodeURIComponent(payload.complaint_id)}`;
            if (!location.pathname.startsWith('/admin/') && !location.pathname.startsWith('/staff/') && !location.pathname.startsWith('/field-staff/')) return `/khieu-nai?id=${encodeURIComponent(payload.complaint_id)}`;
        }
        if (!payload?.order_id) return null;
        const orderId = encodeURIComponent(payload.order_id);
        const p = location.pathname;
        if (p.startsWith('/shop-owner/')) return `/shop-owner/don-hang?id=${orderId}`;
        if (p.startsWith('/staff/')) return '/staff/xuat-kho';
        if (p.startsWith('/field-staff/')) return payload?.shipment_id ? `/field-staff/giao-hang?id=${encodeURIComponent(payload.shipment_id)}` : '/field-staff/giao-hang';
        if (p.startsWith('/admin/')) return null;
        return `/don-hang-cua-toi?id=${orderId}`;
    }

    async function refreshUnreadCount() {
        if (document.getElementById('loginModal') || !$$('[data-noti-count]').length) return;
        const res = await fetch('/api/thong-bao/so-chua-doc', { headers: { Accept: 'application/json' } }).catch(() => null);
        const ct = res?.headers.get('Content-Type') || '';
        if (!res || !res.ok || !ct.includes('application/json')) return;
        const data = await res.json();
        const count = Number(data?.so_chua_doc || 0);
        $$('[data-noti-count]').forEach((el) => {
            el.textContent = count > 99 && el.closest('.header-notifications') ? '99+' : count;
            el.hidden = !count;
        });
    }

    function noticeMeta(n) {
        const [label, kind] = LOAI[n.loai] || [n.loai || 'Thông báo', ''];
        return `<span class="badge ${kind ? 'badge-' + kind : ''}">${esc(label)}</span>
            <time class="small muted" datetime="${esc(n.ngay_tao)}">${esc(fmtWhen(n.ngay_tao))}</time>`;
    }

    function relatedLabel(link) {
        return link.startsWith('/khieu-nai') ? 'Xem khiếu nại' : 'Xem đơn hàng';
    }

    function customerNotice(n, link) {
        return `<article class="notice-row ${n.da_doc ? '' : 'unread'}">
            <a class="notice-preview" href="/thong-bao/chi-tiet?id=${encodeURIComponent(n.id)}">
                <span class="notice-meta">${noticeMeta(n)}
                    ${n.da_doc ? '' : '<span class="notice-unread">Chưa đọc</span>'}
                </span>
                <strong>${esc(n.tieu_de)}</strong>
                <span class="notice-summary muted">${esc(n.noi_dung)}</span>
            </a>
            ${link || !n.da_doc ? `<div class="notice-actions">
                ${link ? `<a href="${esc(link)}">${relatedLabel(link)}</a>` : ''}
                ${n.da_doc ? '' : `<button type="button" data-mark-read="${esc(n.id)}">Đánh dấu đã đọc</button>`}
            </div>` : ''}
        </article>`;
    }

    async function loadList(listEl, readAllBtn) {
        listEl.innerHTML = '<p class="card empty-state">Đang tải thông báo...</p>';
        try {
            const res = await fetch('/api/thong-bao', { headers: { Accept: 'application/json' } });
            if (!res.ok) throw new Error('Không tải được danh sách thông báo.');
            const items = await res.json();
            if (readAllBtn) readAllBtn.disabled = !items.some((n) => !n.da_doc);
            if (!items.length) {
                listEl.innerHTML = '<p class="card empty-state">Chưa có thông báo.</p>';
                return;
            }
            const isCustomer = !/^\/(admin|shop-owner|staff|field-staff)\//.test(location.pathname);
            listEl.innerHTML = items.map((n) => {
                const payload = parsePayload(n.du_lieu);
                const link = targetLink(payload);
                if (isCustomer) return customerNotice(n, link);
                const [label, kind] = LOAI[n.loai] || [n.loai || 'Thông báo', ''];
                return `
                <article class="card notification-item ${n.da_doc ? '' : 'unread'}">
                    <div class="grow">
                        <div class="row mb-8">
                            <span class="badge ${kind ? 'badge-' + kind : ''}">${esc(label)}</span>
                            ${n.da_doc ? '' : '<span class="badge badge-warning">Chưa đọc</span>'}
                            <span class="small muted">${esc(fmtWhen(n.ngay_tao))}</span>
                        </div>
                        <h3 class="m-0">${esc(n.tieu_de)}</h3>
                        <p class="mt-8 mb-0 muted">${esc(n.noi_dung)}</p>
                        <div class="row mt-12">
                            ${link ? `<a class="btn btn-outline btn-sm" href="${link}">Xem chi tiết đơn</a>` : ''}
                            ${n.da_doc ? '' : `<button class="btn btn-outline btn-sm" type="button" data-mark-read="${n.id}">Đánh dấu đã đọc</button>`}
                        </div>
                    </div>
                </article>`;
            }).join('');
        } catch (err) {
            listEl.innerHTML = `<p class="card empty-state" role="alert">${esc(err.message)}</p>`;
        }
    }

    async function initNotifications() {
        const listEl = $('.notification-list');
        if (!listEl) return;
        const readAllBtn = $('[data-read-all]') || $('.page-head button');

        listEl.addEventListener('click', async (e) => {
            const btn = e.target.closest('[data-mark-read]');
            if (!btn) return;
            btn.disabled = true;
            try {
                await postJson(`/api/thong-bao/${btn.dataset.markRead}/da-doc`, undefined, 'PATCH');
                await loadList(listEl, readAllBtn);
                refreshUnreadCount();
            } catch (err) {
                btn.disabled = false;
                toast(err.message, 'error');
            }
        });

        if (readAllBtn) {
            readAllBtn.addEventListener('click', async () => {
                readAllBtn.disabled = true;
                try {
                    await postJson('/api/thong-bao/doc-tat-ca', undefined, 'PATCH');
                    toast('Đã đánh dấu tất cả là đã đọc', 'success');
                    await loadList(listEl, readAllBtn);
                    refreshUnreadCount();
                } catch (err) {
                    readAllBtn.disabled = false;
                    toast(err.message, 'error');
                }
            });
        }

        await loadList(listEl, readAllBtn);
    }

    async function initNotificationDetail() {
        const root = $('#notificationDetail');
        if (!root) return;
        const id = new URLSearchParams(location.search).get('id');
        if (!id) {
            root.innerHTML = '<p class="card empty-state">Không tìm thấy thông báo.</p>';
            return;
        }
        try {
            const res = await fetch(`/api/thong-bao/${encodeURIComponent(id)}`, { headers: { Accept: 'application/json' } });
            if (!res.ok) throw new Error('Không có thông báo này.');
            const n = await res.json();
            if (!n.da_doc) {
                await postJson(`/api/thong-bao/${n.id}/da-doc`, undefined, 'PATCH')
                    .catch(() => toast('Chưa thể đánh dấu đã đọc.', 'error'));
            }
            const link = targetLink(parsePayload(n.du_lieu));
            root.innerHTML = `
            <article class="card card-body">
                <div class="notice-meta">${noticeMeta(n)}</div>
                <h1>${esc(n.tieu_de)}</h1>
                <p>${esc(n.noi_dung)}</p>
                ${link ? `<a class="btn btn-primary btn-sm" href="${esc(link)}">${relatedLabel(link)}</a>` : ''}
            </article>`;
        } catch (err) {
            root.innerHTML = `<p class="card empty-state" role="alert">${esc(err.message)}</p>`;
        }
    }

    document.addEventListener('DOMContentLoaded', async () => {
        const page = document.body.dataset.page;
        if (page === 'notifications') initNotifications();
        if (page === 'notification-detail') await initNotificationDetail();
        refreshUnreadCount();
    });
})();
