'use strict';
(() => {
    async function receive(x, reload) {
        const lot = await CT.get('lo-thu-hoach/' + x.id);
        const pending = lot.history.filter(b => b.received_kg == null);
        if (!pending.length) { reload(); return toast('Đã xác nhận bàn giao.', 'warning'); }
        const first = pending[0];
        const form = BO.form('Kiểm chất lượng · ' + x.lot_code,
            (pending.length === 1 ? '<p class="muted">Khối lượng nhập · ' + BO.kg(first.handed_kg) + '</p><input type="hidden" name="handover" value="' + first.id + '">'
                : BO.select('handover', 'Biên nhận', pending.map(b => [b.id, b.recorded_at.replace('T', ' ') + ' · ' + BO.kg(b.handed_kg)]), first.id, { attrs: 'required' }))
            + '<div class="form-grid">' + BO.input('received_kg', 'Kg đạt', { type: 'number', attrs: 'required min="0" step="0.001"', hint: 'Nhập 0 nếu không đạt. Mỗi lần bàn giao chỉ xác nhận một lần.' })
            + BO.input('loss', 'Kg không đạt', { attrs: 'readonly', hint: 'Tự tính từ khối lượng nhập.' })
            + BO.input('rejection_reason', 'Lý do không đạt', { attrs: 'maxlength="255"', cls: 'full' })
            + '</div>', async data => {
                if (Number(data.received_kg) < Number(kg.max) && !data.rejection_reason?.trim()) {
                    throw Object.assign(new Error('Cần ghi lý do cho phần không đạt.'), { status: 422, data: { field: 'rejection_reason' } });
                }
                await BO.send(CT.api('ban-giao/' + data.handover + '/nhan-kho'), { received_kg: data.received_kg, rejection_reason: Number(data.received_kg) < Number(kg.max) ? data.rejection_reason.trim() : null });
                toast('Đã xác nhận số kg đạt.');
                reload();
            }, { ok: 'Xác nhận kg đạt', confirmMessage:d=>'Xác nhận '+d.received_kg+' kg đạt yêu cầu?' });
        const { handover, received_kg: kg, loss, rejection_reason: reason } = form.elements;
        kg.oninput = () => {
            const valid = kg.value !== '' && kg.validity.valid;
            const grams = Math.round(Number(kg.max) * 1000) - Math.round(Number(kg.value) * 1000);
            loss.value = valid ? String(grams / 1000) : '';
            reason.required = valid && grams > 0;
            reason.disabled = !reason.required;
        };
        handover.onchange = () => {
            const selected = pending.find(b => String(b.id) === handover.value);
            reason.value = '';
            kg.value = kg.max = selected?.handed_kg ?? '';
            kg.oninput();
        };
        handover.onchange();
    }

    CT.listPage({ path: 'lo-thu-hoach', cols: CT.lotCols, acts: (x, reload) => {
        const actions = [['Chi tiết', () => CT.lotDetail(x)]];
        if (!['pending_qc', 'passed'].includes(x.status_code)) return actions;
        const remaining = Math.round((x.quantity_kg - x.handed_kg) * 1000) / 1000;
        if (x.gia_nhap_kg!=null && remaining > 0 && Number(x.handed_kg) === 0 && x.status_code === 'pending_qc') actions.push(['Bàn giao', () => CT.open('Chỉ bàn giao một lần · ' + x.lot_code,
            [['handed_kg', 'Khối lượng bàn giao (kg)', 'number']],
            'lo/' + x.id + '/ban-giao', { done: reload, confirmMessage:d=>'Bàn giao '+d.handed_kg+' kg của lô '+x.lot_code+'? Chỉ bàn giao một lần.', values: { handed_kg: remaining } })]);
        if (Number(x.pending_count)) actions.push(['Xác nhận kg đạt', () => receive(x, reload)]);
        return actions;
    } });
})();
