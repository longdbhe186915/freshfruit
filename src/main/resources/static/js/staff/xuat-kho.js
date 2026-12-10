'use strict';
/*
 * Màn xuất kho: hàng đợi (GET /hang-doi-xuat) -> mở đơn (?phieu=) -> quét QR từng dòng -> hoàn tất xuất.
 * Mỗi lần quét / đổi lô / hoàn tất là một PATCH vào /phieu-nhat; lỗi server hiện tại ô quét.
 */
(() => {
    const base = '/staff/xuat-kho';
    const slipId = BO.params().get('phieu');

    function queue() {
        const table = BO.list(BO.app, {
            heads: ['Mã đơn', 'Khách hàng', 'Ngày giao', 'Số dòng', 'Thao tác'],
            load: () => BO.get('/api/quan-tri/hang-doi-xuat').then((rows) => rows
                .map((r) => ({ ...r, id: r.don_id }))
                .sort((a, b) => a.ngay_giao.localeCompare(b.ngay_giao))),
            empty: 'Không có đơn nào chờ xuất.',
            row: (o) => `<tr><td>${esc(o.ma_don)}</td><td>${esc(o.khach)}</td><td>${BO.date(o.ngay_giao)}</td><td>${BO.num(o.so_dong)}</td>
                <td class="cell-actions">${BO.button('open', 'Mở đơn', o.id)}</td></tr>`
        });
        BO.on(BO.app, {
            // Phiếu nhặt là chi tiết của backend: chưa có thì tạo ngầm khi mở đơn.
            open: async (id) => {
                const order = table.find(id);
                const pick = order.phieu_nhat_id ?? (await BO.send('/api/quan-tri/phieu-nhat', { don_id: order.don_id })).id;
                location.href = `${base}?phieu=${encodeURIComponent(pick)}`;
            }
        });
    }

    function slipPage() {
        BO.actions.innerHTML = `<a class="btn btn-outline" href="${base}">Về hàng đợi</a>`;
        const url = `/api/quan-tri/phieu-nhat/${encodeURIComponent(slipId)}`;
        let slip;
        const load = () => BO.view(BO.app, () => BO.get(url), (data) => { slip = data; draw(); });

        function draw() {
            const done = slip.dong.every((d) => d.da_doi_chieu);
            BO.app.innerHTML = `<div class="card"><div class="card-header"><h3>Đơn ${esc(slip.ma_don)}</h3><span class="muted">Giao ngày ${BO.date(slip.ngay_giao)}</span></div>
                <div class="table-wrap"><table class="data-table"><thead><tr><th>SKU</th><th>Sản phẩm</th><th>Lô</th><th>Hạn dùng</th><th>Số lượng</th><th>Quét QR đối chiếu</th><th>Thao tác</th></tr></thead>
                <tbody>${slip.dong.map((d) => `<tr><td>${esc(d.sku)}</td><td>${esc(d.ten_san_pham)}</td><td>${esc(d.ma_lo)}</td><td>${BO.date(d.han_dung)}</td><td>${BO.num(d.so_luong)}</td>
                    <td>${d.da_doi_chieu ? BO.badge('Đã đối chiếu', 'success')
                        : `<form data-line="${esc(d.id)}" novalidate><div class="field" data-field="ma_qr"><input class="input" name="ma_qr" aria-label="Mã QR của ${esc(d.sku)}, lô ${esc(d.ma_lo)}" autocomplete="off" placeholder="Quét mã rồi Enter"></div></form>`}</td>
                    <td class="cell-actions">${BO.button('swap', 'Đổi lô', d.id)}</td></tr>`).join('')}</tbody></table></div>
                <div class="card-body"><button class="btn btn-primary" type="button" data-act="finish" ${done ? '' : 'disabled'}>Hoàn tất xuất</button>
                    ${done ? '' : '<div class="muted small">Cần đối chiếu mọi dòng trước khi hoàn tất.</div>'}</div></div>`;
            $('[name="ma_qr"]', BO.app)?.focus();
        }

        BO.app.addEventListener('submit', async (e) => {
            e.preventDefault();
            const form = e.target, input = form.elements.ma_qr;
            if (input.readOnly) return;
            BO.clearErrors(form);
            if (!input.value.trim()) return BO.fieldError(form, 'ma_qr', 'Hãy quét mã QR.');
            input.readOnly = true;
            try {
                await BO.send(`/api/quan-tri/phieu-nhat/dong/${form.dataset.line}`, { ma_qr: input.value.trim() }, 'PATCH');
                slip.dong.find((d) => String(d.id) === form.dataset.line).da_doi_chieu = true;
                draw();
            } catch (err) {
                // Sai SKU, lô bị khóa: server nêu lý do, hiện đỏ ngay tại ô quét.
                input.readOnly = false;
                BO.fieldError(form, 'ma_qr', err.message);
                input.select();
            }
        });

        function swap(line) {
            const lots = (line.lo_thay_the || []).filter((l) => l.ton_kha_dung >= line.so_luong && l.han_dung >= BO.today());
            if (!lots.length) throw new Error('Không có lô khác còn hạn và đủ tồn.');
            BO.form(`Đổi lô cho ${line.sku}`,
                `<div class="form-grid">${BO.select('lo_id', 'Lô mới', lots.map((l) => [l.lo_id, `${l.ma_lo}, hạn ${BO.date(l.han_dung)}, khả dụng ${BO.num(l.ton_kha_dung)}`]), '', { attrs: 'required', cls: 'full' })}
                 ${BO.input('ly_do', 'Lý do đổi lô', { attrs: 'required maxlength="255"', cls: 'full' })}</div>`,
                async (v) => {
                    await BO.send(`/api/quan-tri/phieu-nhat/dong/${line.id}`, { lo_id: Number(v.lo_id), ly_do: v.ly_do }, 'PATCH');
                    toast('Đã đổi lô, hãy quét lại.');
                    load();
                }, { ok: 'Đổi lô' });
        }

        BO.on(BO.app, {
            swap: (id) => swap(slip.dong.find((d) => String(d.id) === id)),
            finish: async () => {
                await BO.send(url, { hoan_tat: true }, 'PATCH');
                BO.app.innerHTML = `<div class="card"><div class="empty-state"><p>Đơn ${esc(slip.ma_don)} đã chuyển sang ${BO.badge('Đã xuất kho', 'success')}</p>
                    <a class="btn btn-primary" href="${base}">Về hàng đợi</a></div></div>`;
            }
        });
        load();
    }

    if (slipId) slipPage(); else queue();
})();
