'use strict';

// GET /shop-owner/khuyen-mai. Mỗi quy cách có một lịch riêng và giữ nguyên giá gốc.
(() => {
    const spec = (v) => `${BO.num(v.so_luong)} ${v.don_vi}`;
    const saleName = (v) => v.khuyen_mai.ten || `Khuyến mãi · ${v.sku}`;
    const times = (value) => esc(BO.date(value) + ' ' + value.slice(11, 16));
    const states = {
        active: ['Đang giảm', 'success'],
        scheduled: ['Sắp diễn ra', 'info'],
        ended: ['Đã hết hạn', 'warning'],
        none: ['Chưa đặt', '']
    };

    function state(sale) {
        if (!sale) return 'none';
        const now = Date.now();
        if (now >= Date.parse(sale.ket_thuc + '+07:00')) return 'ended';
        return now >= Date.parse(sale.bat_dau + '+07:00') ? 'active' : 'scheduled';
    }

    async function load() {
        const [products, rows] = await Promise.all([
            BO.get('/api/quan-tri/san-pham'),
            BO.get('/api/quan-tri/bien-the')
        ]);
        const changes = rows.flatMap(({ khuyen_mai: sale }) => {
            const status = state(sale);
            if (status !== 'scheduled' && status !== 'active') return [];
            return [{ ket_thuc_khuyen_mai: (status === 'scheduled' ? sale.bat_dau : sale.ket_thuc) + '+07:00' }];
        });
        schedulePriceRefresh(changes, () => variants.reload());
        const grouped = Map.groupBy(rows, (v) => v.san_pham_id);
        return products.flatMap((p) => (grouped.get(p.id) || [null]).map((v) => ({
            ...v, ten_san_pham: p.ten, anh: p.anh_dai_dien
        }))).sort((a, b) => {
            if (a.sap_het_han && b.sap_het_han) return a.han_gan_nhat.localeCompare(b.han_gan_nhat);
            return Number(!!b.sap_het_han) - Number(!!a.sap_het_han);
        });
    }

    function expiry(v) {
        if (!v.han_gan_nhat) return 'Chưa có hàng đủ điều kiện';
        return esc(BO.date(v.han_gan_nhat)) + (v.sap_het_han ? '<br>' + BO.badge('Sắp hết hạn', 'warning') : '');
    }

    function actions(v, status) {
        if (status === 'active') return BO.button('endSale', 'Kết thúc sớm', v.id);
        const remove = status === 'scheduled' ? BO.button('removeSale', 'Xóa lịch', v.id, 'danger') : '';
        if (!v.id || !(v.gia > 0)) {
            return `<a href="/shop-owner/bien-the">${v.id ? 'Đặt giá gốc' : 'Thêm quy cách'}</a>` + remove;
        }
        if (!v.han_gan_nhat) return remove || '<span class="muted">Không đủ hàng</span>';
        const label = status === 'scheduled' ? 'Sửa lịch' : status === 'ended' ? 'Tạo lịch mới' : 'Đặt giảm giá';
        return BO.button('promotion', label, v.id) + remove;
    }

    function row(v) {
        const sale = v.khuyen_mai;
        const status = state(sale);
        const image = v.anh ? `<img class="thumb-sm" src="${esc(v.anh)}" alt="" loading="lazy">` : '';
        const price = sale && v.gia != null ? Math.max(0, v.gia - sale.so_tien_giam) : null;
        const planned = sale?.ket_thuc_du_kien ? `<br><small class="muted">Dự kiến đến ${times(sale.ket_thuc_du_kien)}</small>` : '';
        return `<tr>
            <td><div class="row">${image}<div><strong>${esc(v.ten_san_pham)}</strong>
                <div class="muted small">${esc(v.sku || '')}</div></div></div></td>
            <td>${v.id ? esc(spec(v)) : 'Chưa có'}</td>
            <td>${expiry(v)}</td>
            <td>${v.gia == null ? '—' : money(v.gia)}</td>
            <td>${sale ? `<div>${esc(saleName(v))}</div>` : ''}
                ${price == null ? '—' : `<strong>${money(price)}</strong><div class="muted small">Giảm ${money(v.gia - price)}</div>`}</td>
            <td>${sale ? `${times(sale.bat_dau)}<br>đến ${times(sale.ket_thuc)}${planned}` : '—'}</td>
            <td>${BO.badge(...states[status])}</td>
            <td><div class="cell-actions">${actions(v, status)}</div></td>
        </tr>`;
    }

    const variants = BO.list(BO.app, {
        heads: ['Sản phẩm', 'Quy cách', 'Hạn dùng gần nhất', 'Giá gốc', 'Khuyến mãi', 'Thời gian', 'Trạng thái', 'Thao tác'],
        load, row, empty: 'Không tìm thấy sản phẩm phù hợp.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm khuyến mãi, sản phẩm, SKU'),
                test: (v, q) => khopTuKhoa(v.ten_san_pham, q) || khopTuKhoa(v.sku, q) || (v.khuyen_mai && khopTuKhoa(saleName(v), q)) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', Object.entries(states).map(([k, [label]]) => [k, label])),
                test: (v, value) => state(v.khuyen_mai) === value },
            { name: 'han_dung', html: BO.filter('han_dung', 'Mọi hạn dùng', [['gan', 'Sắp hết hạn']]),
                test: (v) => v.sap_het_han }
        ]
    });

    function promotion(v) {
        const status = state(v.khuyen_mai);
        if (!v.han_gan_nhat || status === 'active') return variants.reload();
        const schedule = status === 'scheduled' ? v.khuyen_mai : null;
        const form = BO.form(`Khuyến mãi · ${v.ten_san_pham} (${spec(v)})`,
            `<p>Giá gốc <strong>${money(v.gia)}</strong></p>
             <p>Hạn dùng gần nhất · ${expiry(v)}</p>
             <p class="muted small">Giá giảm áp dụng cho cả quy cách, bao gồm các lô còn hạn dài hơn.</p>
             <div class="form-grid">
                ${BO.input('ten', 'Tên khuyến mãi', { cls: 'full', value: schedule ? saleName(v) : '',
                    attrs: 'required maxlength="100"' })}
                ${BO.input('so_tien_giam', 'Số tiền giảm (đ)', { type: 'number', cls: 'full',
                    value: schedule?.so_tien_giam ?? '', attrs: `required min="1" max="${Number(v.gia)}" step="1"` })}
                ${BO.input('bat_dau', 'Bắt đầu', { type: 'datetime-local', value: schedule?.bat_dau ?? '', attrs: 'required' })}
                ${BO.input('ket_thuc', 'Kết thúc', { type: 'datetime-local', value: schedule?.ket_thuc ?? '', attrs: 'required' })}
             </div>
             <p class="muted small mt-8">Giờ Việt Nam. Mỗi quy cách có một lịch giảm giá.</p>
             <p class="mt-16" data-sale-preview aria-live="polite"></p>`,
            async (values) => {
                await BO.send(`/api/quan-tri/bien-the/${v.id}/khuyen-mai`, {
                    ten: values.ten, phien_ban: v.khuyen_mai?.phien_ban ?? null,
                    so_tien_giam: Number(values.so_tien_giam), bat_dau: values.bat_dau, ket_thuc: values.ket_thuc
                }, 'PUT');
                toast('Đã lưu giá khuyến mãi.');
                variants.reload();
            }, { ok: schedule ? 'Cập nhật lịch' : 'Lưu khuyến mãi' });
        const amount = $('[name="so_tien_giam"]', form);
        function preview() {
            const discount = Number(amount.value);
            $('[data-sale-preview]', form).textContent = discount > 0 && discount <= v.gia && Number.isInteger(discount)
                ? 'Giá khuyến mãi ' + money(v.gia - discount) : '';
        }
        amount.addEventListener('input', preview);
        preview();
    }

    function confirmChange(v, end) {
        const sale = v.khuyen_mai;
        if (state(sale) !== (end ? 'active' : 'scheduled')) return variants.reload();
        const label = end ? 'Kết thúc sớm' : 'Xóa lịch';
        const message = `${label} “${saleName(v)}” cho ${v.ten_san_pham} (${spec(v)})?`;
        const url = `/api/quan-tri/bien-the/${v.id}/khuyen-mai`;
        return BO.confirm(label, message + (end ? ' Giá gốc sẽ áp dụng ngay. Đơn đã đặt giữ nguyên giá.' : ''), label, async () => {
            if (end) await BO.send(url + '/ket-thuc', { phien_ban: sale.phien_ban }, 'POST');
            else await BO.send(url + '?phien_ban=' + encodeURIComponent(sale.phien_ban), undefined, 'DELETE');
            toast(end ? 'Đã kết thúc khuyến mãi.' : 'Đã xóa lịch khuyến mãi.');
            variants.reload();
        });
    }

    BO.on(BO.app, {
        promotion: (id) => promotion(variants.find(id)),
        removeSale: (id) => confirmChange(variants.find(id), false),
        endSale: (id) => confirmChange(variants.find(id), true)
    });
})();
