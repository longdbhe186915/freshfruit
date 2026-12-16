'use strict';

// GET /shop-owner/khuyen-mai. Mỗi quy cách có một lịch riêng và giữ nguyên giá gốc.
(() => {
    const spec = (v) => `${BO.num(v.so_luong)} ${v.don_vi}`;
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
        const grouped = Map.groupBy(rows, (v) => v.san_pham_id);
        return products.flatMap((p) => (grouped.get(p.id) || [null]).map((v) => ({
            ...v, ten_san_pham: p.ten, anh: p.anh_dai_dien
        })));
    }

    function row(v) {
        const sale = v.khuyen_mai;
        const image = v.anh ? `<img class="thumb-sm" src="${esc(v.anh)}" alt="" loading="lazy">` : '';
        const price = sale && v.gia != null ? Math.max(0, v.gia - sale.so_tien_giam) : null;
        const edit = v.gia > 0 ? BO.button('promotion', sale ? 'Sửa lịch' : 'Đặt giảm giá', v.id)
            : `<a href="/shop-owner/bien-the">${v.id ? 'Đặt giá gốc' : 'Thêm quy cách'}</a>`;
        return `<tr>
            <td><div class="row">${image}<div><strong>${esc(v.ten_san_pham)}</strong>
                <div class="muted small">${esc(v.sku || '')}</div></div></div></td>
            <td>${v.id ? esc(spec(v)) : 'Chưa có'}</td>
            <td>${v.gia == null ? '—' : money(v.gia)}</td>
            <td>${price == null ? '—' : `<strong>${money(price)}</strong><div class="muted small">Giảm ${money(v.gia - price)}</div>`}</td>
            <td>${sale ? `${times(sale.bat_dau)}<br>đến ${times(sale.ket_thuc)}` : '—'}</td>
            <td>${BO.badge(...states[state(sale)])}</td>
            <td><div class="cell-actions">${edit}${sale ? BO.button('removeSale', 'Gỡ', v.id) : ''}</div></td>
        </tr>`;
    }

    const variants = BO.list(BO.app, {
        heads: ['Sản phẩm', 'Quy cách', 'Giá gốc', 'Giá khuyến mãi', 'Thời gian', 'Trạng thái', 'Thao tác'],
        load, row, empty: 'Không tìm thấy sản phẩm phù hợp.',
        filters: [
            { name: 'q', html: BO.search('q', 'Tìm sản phẩm hoặc SKU'),
                test: (v, q) => khopTuKhoa(v.ten_san_pham, q) || khopTuKhoa(v.sku, q) },
            { name: 'trang_thai', html: BO.filter('trang_thai', 'Mọi trạng thái', Object.entries(states).map(([k, [label]]) => [k, label])),
                test: (v, value) => state(v.khuyen_mai) === value }
        ]
    });

    function promotion(v) {
        const schedule = v.khuyen_mai;
        const form = BO.form(`Khuyến mãi · ${v.ten_san_pham} (${spec(v)})`,
            `<p>Giá gốc <strong>${money(v.gia)}</strong></p>
             <div class="form-grid">
                ${BO.input('so_tien_giam', 'Số tiền giảm (đ)', { type: 'number', cls: 'full',
                    value: schedule?.so_tien_giam ?? '', attrs: `required min="1" max="${Number(v.gia)}" step="1"` })}
                ${BO.input('bat_dau', 'Bắt đầu', { type: 'datetime-local', value: schedule?.bat_dau ?? '', attrs: 'required' })}
                ${BO.input('ket_thuc', 'Kết thúc', { type: 'datetime-local', value: schedule?.ket_thuc ?? '', attrs: 'required' })}
             </div>
             <p class="muted small mt-8">Giờ Việt Nam. Mỗi quy cách có một lịch giảm giá.</p>
             <p class="mt-16" data-sale-preview aria-live="polite"></p>`,
            async (values) => {
                await BO.send(`/api/quan-tri/bien-the/${v.id}/khuyen-mai`, {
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

    BO.on(BO.app, {
        promotion: (id) => promotion(variants.find(id)),
        removeSale: (id) => {
            const v = variants.find(id);
            BO.confirm('Gỡ khuyến mãi', `Gỡ lịch giảm giá của ${v.ten_san_pham} (${spec(v)})?`, 'Gỡ', async () => {
                await BO.send(`/api/quan-tri/bien-the/${id}/khuyen-mai`, undefined, 'DELETE');
                toast('Đã gỡ khuyến mãi.');
                variants.reload();
            });
        }
    });
})();
