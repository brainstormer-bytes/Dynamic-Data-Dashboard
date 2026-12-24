import React from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Line,
  LineChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import type { ChartType, MetricResult } from '../api/types';

const formatNumber = (value: number): string =>
  new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 }).format(value);

interface ChartRendererProps {
  chartType: ChartType;
  result: MetricResult;
  height?: number;
}

export const ChartRenderer: React.FC<ChartRendererProps> = ({ chartType, result, height = 250 }) => {
  if (chartType === 'KPI') {
    const value = result.points[0]?.value ?? 0;
    return (
      <div
        style={{
          minHeight: Math.min(height, 140),
          display: 'flex',
          flexDirection: 'column',
          justifyContent: 'center',
          gap: '0.4rem',
        }}
      >
        <div className="kpi-value">{formatNumber(value)}</div>
        <div className="muted small">
          {result.aggregation} of <strong>{result.metricField}</strong>
        </div>
      </div>
    );
  }

  if (!result.points.length) {
    return (
      <div className="empty-state" style={{ padding: '2rem 1rem' }}>
        <span>No data matched the current filters.</span>
      </div>
    );
  }

  if (chartType === 'BAR') {
    return (
      <div style={{ width: '100%', height }}>
        <ResponsiveContainer>
          <BarChart data={result.points} margin={{ top: 10, right: 16, left: 4, bottom: 20 }}>
            <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
            <XAxis dataKey="label" tick={{ fontSize: 12, fill: '#64748b' }} />
            <YAxis tick={{ fontSize: 12, fill: '#64748b' }} />
            <Tooltip formatter={(val: number) => formatNumber(Number(val))} />
            <Bar dataKey="value" fill="#4f46e5" radius={[6, 6, 0, 0]} />
          </BarChart>
        </ResponsiveContainer>
      </div>
    );
  }

  return (
    <div style={{ width: '100%', height }}>
      <ResponsiveContainer>
        <LineChart data={result.points} margin={{ top: 10, right: 16, left: 4, bottom: 20 }}>
          <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
          <XAxis dataKey="label" tick={{ fontSize: 12, fill: '#64748b' }} />
          <YAxis tick={{ fontSize: 12, fill: '#64748b' }} />
          <Tooltip formatter={(val: number) => formatNumber(Number(val))} />
          <Line type="monotone" dataKey="value" stroke="#4f46e5" strokeWidth={2.5} dot={{ r: 3 }} />
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
};
