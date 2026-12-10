import { type ResearchReport, researchReportToJson, researchReportToText } from './ResearchModels';

const REPORT_STORAGE_KEY = 'huawei_inspector_last_research_report_v2';

export interface SavedResearchSummary {
  savedAtMillis: number;
  baseUrl: string;
  status: string;
  documentsCount: number;
  endpointsCount: number;
  availableCount: number;
  json: string;
  text: string;
}

export const ResearchReportStore = {
  save(report: ResearchReport): string[] {
    const json = researchReportToJson(report);
    const text = researchReportToText(report);
    const summary: SavedResearchSummary = {
      savedAtMillis: Date.now(),
      baseUrl: report.baseUrl,
      status: report.status,
      documentsCount: report.documents.length,
      endpointsCount: report.endpoints.length,
      availableCount: report.endpoints.filter((e) => e.status === 'AVAILABLE').length,
      json,
      text,
    };
    try {
      localStorage.setItem(REPORT_STORAGE_KEY, JSON.stringify(summary));
      return ['research-report.json', 'research-report.txt'];
    } catch {
      return [];
    }
  },

  loadLatestSummary(): SavedResearchSummary | null {
    try {
      const raw = localStorage.getItem(REPORT_STORAGE_KEY);
      if (!raw) return null;
      return JSON.parse(raw) as SavedResearchSummary;
    } catch {
      return null;
    }
  },
};
