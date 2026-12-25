#!/usr/bin/env python3
"""File Excel tổng hợp cho anh: 2 sheet "Feedback" và "Bug issue".

Dùng:  python3 tong_hop.py <data.json> <tong-hop.xlsx>
Đọc:   data.json của trang tổng quan (mục "fb" = feedback Karen gom, mục "qa" = lỗi Ellen tìm)
Ghi:   tong-hop.xlsx (đăng lên trang tổng quan cùng data.json, không đẩy GitHub)
"""
import json, sys
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.worksheet.datavalidation import DataValidation

src, out = sys.argv[1], sys.argv[2]
d = json.load(open(src, encoding='utf-8'))
fb = (d.get('fb') or {}).get('items', [])
issues = (d.get('qa') or {}).get('issues', [])
SEV = {'Cao': 0, 'Vừa': 1, 'Thấp': 2}
FILL = {'Cao': 'FFE1E1', 'Vừa': 'FFF3D6', 'Thấp': 'EEF6EE'}
thin = Side(style='thin', color='E5E5E5')
DONE = ('Đã sửa',)


def sheet(ws, cols, rows, color, sev_col, dec_col):
    for i, (c, w) in enumerate(cols, 1):
        cell = ws.cell(row=1, column=i, value=c)
        cell.font = Font(bold=True, color='FFFFFF'); cell.fill = PatternFill('solid', fgColor=color)
        cell.alignment = Alignment(vertical='center', wrap_text=True)
        ws.column_dimensions[cell.column_letter].width = w
    ws.row_dimensions[1].height = 30
    ws.freeze_panes = 'A2'
    for r, vals in enumerate(rows, 2):
        for c, v in enumerate(vals, 1):
            cell = ws.cell(row=r, column=c, value=v)
            cell.alignment = Alignment(vertical='top', wrap_text=True); cell.border = Border(bottom=thin)
        sev = vals[sev_col - 1]
        if sev in FILL: ws.cell(row=r, column=sev_col).fill = PatternFill('solid', fgColor=FILL[sev])
        if str(vals[-3] if dec_col else '').startswith('Đã sửa'):
            for c in range(1, len(vals) + 1): ws.cell(row=r, column=c).font = Font(color='7A7A7A')
    n = max(2, len(rows) + 1)
    dv = DataValidation(type='list', formula1='"Sửa,Bỏ qua,Để sau"', allow_blank=True)
    ws.add_data_validation(dv); dv.add(f'{ws.cell(row=2, column=dec_col).column_letter}2:{ws.cell(row=2, column=dec_col).column_letter}{n}')
    ws.auto_filter.ref = f'A1:{ws.cell(row=1, column=len(cols)).column_letter}{n}'


# --- Sheet 1: Feedback (Karen gom, Ellen kiểm) ---
wf = Workbook(); ws = wf.active; ws.title = 'Feedback'
VER = {'Hợp lý': 0, 'Chưa rõ': 1, 'Không hợp lý': 2}
fbs = sorted(fb, key=lambda x: (str(x.get('status', '')).startswith('Đã sửa'), VER.get(x.get('verdict'), 3), SEV.get(x.get('priority'), 3), x['id']))
sheet(ws, [('Mã', 8), ('Ngày', 11), ('Nguồn', 12), ('Loại', 12), ('Feedback (ẩn danh)', 50), ('Số người', 8),
           ('Karen đánh giá', 12), ('Lý do', 32), ('Ưu tiên', 9), ('Ellen kiểm', 36), ('Trạng thái', 16), ('Anh duyệt', 11), ('Ghi chú', 28)],
      [[x['id'], x.get('date'), ', '.join(x.get('sources', [])), x.get('type'), x.get('quote'), x.get('count', 1),
        x.get('verdict'), x.get('reason'), x.get('priority'), x.get('ellen', ''), x.get('status'), x.get('decision', ''), x.get('note', '')] for x in fbs],
      '00A86B', 9, 12)

# --- Sheet 2: Bug issue (Ellen tìm) ---
wb2 = wf.create_sheet('Bug issue')
bugs = sorted(issues, key=lambda x: (str(x.get('status', '')).startswith('Đã sửa'), SEV.get(x.get('severity'), 3), x['id']))
sheet(wb2, [('Mã', 8), ('Mức độ', 9), ('Màn hình', 16), ('Vấn đề', 40), ('Chi tiết', 50), ('Cách tái hiện', 40), ('Đề xuất sửa', 36),
            ('Vai người dùng', 16), ('Phát hiện', 11), ('Thấy lần cuối', 12), ('Trạng thái', 16), ('Anh duyệt', 11), ('Ghi chú', 28)],
      [[x['id'], x.get('severity'), x.get('screen'), x.get('title'), x.get('detail'), x.get('steps'), x.get('suggestion'),
        x.get('persona'), x.get('found'), x.get('last_seen'), x.get('status', 'Mới'), x.get('decision', ''), x.get('note', '')] for x in bugs],
      'FF7A59', 2, 12)

wf.save(out)
print('wrote', out, len(fbs), 'feedback,', len(bugs), 'bug')
