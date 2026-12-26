import * as XLSX from 'xlsx';

export const PLANT_TIMEZONE = 'Asia/Kolkata';

export function formatPlantDateTime(value?: string | null): string {
  if (!value) return '-';
  const normalized = /Z$|[+-]\d{2}:\d{2}$/.test(value) ? value : `${value}Z`;
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) return value;
  return new Intl.DateTimeFormat('en-IN', {
    timeZone: PLANT_TIMEZONE,
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(date) + ' IST';
}

export function formatStickerDateTime(value?: string | Date | null): { date: string; time: string } {
  let dateObj: Date;
  if (value instanceof Date) {
    dateObj = value;
  } else if (value) {
    const normalized = /Z$|[+-]\d{2}:\d{2}$/.test(value) ? value : `${value}Z`;
    dateObj = new Date(normalized);
  } else {
    dateObj = new Date();
  }
  if (Number.isNaN(dateObj.getTime())) {
    dateObj = new Date();
  }
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: PLANT_TIMEZONE,
    day: '2-digit',
    month: '2-digit',
    year: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).formatToParts(dateObj);
  const pick = (type: string) => parts.find((p) => p.type === type)?.value || '00';
  const hour = pick('hour') === '24' ? '00' : pick('hour');
  return {
    date: `${pick('day')}/${pick('month')}/${pick('year')}`,
    time: `${hour}:${pick('minute')}:${pick('second')}`,
  };
}

export function downloadBase64Png(base64: string, filename: string) {
  const link = document.createElement('a');
  link.href = `data:image/png;base64,${base64}`;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
}

export function exportRowsToExcel(rows: Record<string, unknown>[], fileName: string, sheetName = 'Report') {
  const metadataRow = [
    [`UNITECH Child Part Traceability - ${sheetName}`],
    [`Generated At: ${formatPlantDateTime(new Date().toISOString())}`],
    [],
  ];
  const wb = XLSX.utils.book_new();
  const ws = XLSX.utils.aoa_to_sheet(metadataRow);
  XLSX.utils.sheet_add_json(ws, rows, { origin: 'A4' });
  XLSX.utils.book_append_sheet(wb, ws, sheetName.slice(0, 31));
  XLSX.writeFile(wb, fileName);
}

export function downloadSampleSapBomExcel(panelNumber = 'PN001') {
  const sampleRows = [
    {
      'Panel Number': panelNumber,
      'Component ID': 'CP001',
      'Component Description': 'Control Wire 1.5 sq.mm Red',
      'Required Quantity': 5,
      Unit: 'NOS',
    },
    {
      'Panel Number': panelNumber,
      'Component ID': 'MCB002',
      'Component Description': 'Main MCB 63A 3-Pole Breaker',
      'Required Quantity': 2,
      Unit: 'NOS',
    },
    {
      'Panel Number': panelNumber,
      'Component ID': 'RLY003',
      'Component Description': '24V DC Auxiliary Control Relay',
      'Required Quantity': 3,
      Unit: 'NOS',
    },
  ];
  const wb = XLSX.utils.book_new();
  const ws = XLSX.utils.json_to_sheet(sampleRows);
  XLSX.utils.book_append_sheet(wb, ws, 'BOM');
  XLSX.writeFile(wb, 'UNITECH_BOM_Template.xlsx');
}

export function formatLifecycleStatus(status?: string): { label: string; badgeClass: string } {
  const s = (status || '').toUpperCase();
  switch (s) {
    case 'DRAFT':
      return { label: 'Draft', badgeClass: 'badge badge-neutral' };
    case 'BOM_UPLOADED':
    case 'ACTIVE':
      return { label: 'BOM Uploaded', badgeClass: 'badge badge-info' };
    case 'WAITING_FOR_STORE':
    case 'STORE_PENDING':
    case 'PENDING':
      return { label: 'Waiting for Store', badgeClass: 'badge badge-warning' };
    case 'MATERIAL_PICKING':
      return { label: 'Material Picking', badgeClass: 'badge badge-info' };
    case 'MATERIAL_ISSUED':
    case 'COMPLETED':
      return { label: 'Material Issued', badgeClass: 'badge badge-info' };
    case 'MATERIAL_RECEIVED':
    case 'RELEASED':
    case 'IN_PRODUCTION':
      return { label: 'Material Received', badgeClass: 'badge badge-info' };
    case 'ASSEMBLY_IN_PROGRESS':
    case 'IN_PROGRESS':
    case 'REWORK':
      return { label: 'Assembly In Progress', badgeClass: 'badge badge-info' };
    case 'STATION_COMPLETED':
      return { label: 'Station Completed', badgeClass: 'badge badge-success' };
    case 'WAITING_FOR_QUALITY':
    case 'QA_PENDING':
      return { label: 'Waiting for Quality', badgeClass: 'badge badge-warning' };
    case 'INSPECTION_IN_PROGRESS':
      return { label: 'Inspection In Progress', badgeClass: 'badge badge-info' };
    case 'APPROVED':
    case 'QA_PASS':
    case 'PASS':
    case 'RELEASED_TO_FINAL':
    case 'VERIFIED':
      return { label: 'Approved', badgeClass: 'badge badge-success' };
    case 'REJECTED':
    case 'QA_FAIL':
    case 'FAIL':
    case 'FAILED':
      return { label: 'Rejected', badgeClass: 'badge badge-danger' };
    case 'DELIVERED':
      return { label: 'Delivered', badgeClass: 'badge badge-success' };
    case 'REPLACEMENT_RECORDED':
    case 'REPLACED':
      return { label: 'Replacement Recorded', badgeClass: 'badge badge-warning' };
    case 'HOLD':
      return { label: 'Hold', badgeClass: 'badge badge-danger' };
    default:
      return { label: status || '-', badgeClass: 'badge badge-neutral' };
  }
}

export function statusBadgeClass(status?: string): string {
  return formatLifecycleStatus(status).badgeClass;
}

export function formatAssemblyStatus(status?: string, scannedCount = 0, totalCount = 0): {
  label: string;
  badgeClass: string;
} {
  const s = (status || '').toUpperCase();
  if (s === 'WAITING_FOR_STORE' || s === 'STORE_PENDING') {
    return { label: 'Waiting for Store', badgeClass: 'badge badge-warning' };
  }
  if (s === 'MATERIAL_PICKING') {
    return { label: 'Material Picking', badgeClass: 'badge badge-info' };
  }
  if (s === 'REJECTED' || s === 'QA_FAIL') {
    return { label: 'Rejected', badgeClass: 'badge badge-danger' };
  }
  if (s === 'REWORK') {
    return { label: 'Assembly In Progress (Rework)', badgeClass: 'badge badge-warning' };
  }
  if (s === 'WAITING_FOR_QUALITY' || s === 'QA_PENDING') {
    return { label: 'Waiting for Quality', badgeClass: 'badge badge-warning' };
  }
  if (s === 'INSPECTION_IN_PROGRESS') {
    return { label: 'Inspection In Progress', badgeClass: 'badge badge-info' };
  }
  if (s === 'APPROVED' || s === 'QA_PASS' || s === 'PASS' || s === 'RELEASED_TO_FINAL') {
    return { label: 'Approved', badgeClass: 'badge badge-success' };
  }
  if (totalCount > 0 && scannedCount >= totalCount) {
    return { label: 'Station Completed', badgeClass: 'badge badge-success' };
  }
  if (scannedCount > 0 || s === 'ASSEMBLY_IN_PROGRESS' || s === 'IN_PROGRESS') {
    return { label: `Assembly In Progress (${scannedCount}/${totalCount})`, badgeClass: 'badge badge-info' };
  }
  if (s === 'MATERIAL_ISSUED') {
    return { label: 'Material Issued', badgeClass: 'badge badge-warning' };
  }
  return { label: 'Material Received', badgeClass: 'badge badge-info' };
}

export function formatStoreStatus(status?: string, checkedCount = 0, totalCount = 0): {
  label: string;
  badgeClass: string;
} {
  const s = (status || '').toUpperCase();
  if (s === 'MATERIAL_ISSUED' || s === 'COMPLETED') {
    return { label: 'Material Issued', badgeClass: 'badge badge-success' };
  }
  if (totalCount > 0 && checkedCount === totalCount) {
    return { label: `Material Picking (${checkedCount}/${totalCount})`, badgeClass: 'badge badge-success' };
  }
  if (checkedCount > 0 || s === 'MATERIAL_PICKING') {
    return { label: `Material Picking (${checkedCount}/${totalCount})`, badgeClass: 'badge badge-info' };
  }
  return { label: 'Waiting for Store', badgeClass: 'badge badge-warning' };
}

export function formatQaStatusLabel(status?: string): string {
  return formatLifecycleStatus(status).label;
}
