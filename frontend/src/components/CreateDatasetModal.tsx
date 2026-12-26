import React, { useState } from 'react';
import { X } from 'lucide-react';
import { datasetsApi } from '../api/endpoints';
import { normalizeApiError } from '../api/errors';
import type { Aggregation, ColumnMetadata, DataType } from '../api/types';

interface FixedColumnDef {
  key: 'region' | 'product' | 'amount' | 'quantity' | 'saleDate';
  defaultLabel: string;
  dataType: DataType;
  groupable: boolean;
  allowedAggregations: Aggregation[];
}

const FIXED_COLUMNS: FixedColumnDef[] = [
  { key: 'region', defaultLabel: 'Region', dataType: 'STRING', groupable: true, allowedAggregations: ['COUNT'] },
  { key: 'product', defaultLabel: 'Product', dataType: 'STRING', groupable: true, allowedAggregations: ['COUNT'] },
  {
    key: 'amount',
    defaultLabel: 'Amount',
    dataType: 'NUMBER',
    groupable: false,
    allowedAggregations: ['SUM', 'COUNT', 'AVG', 'MIN', 'MAX'],
  },
  {
    key: 'quantity',
    defaultLabel: 'Quantity',
    dataType: 'NUMBER',
    groupable: false,
    allowedAggregations: ['SUM', 'COUNT', 'AVG', 'MIN', 'MAX'],
  },
  { key: 'saleDate', defaultLabel: 'Sale Date', dataType: 'DATE', groupable: true, allowedAggregations: ['COUNT'] },
];

const KEY_REGEX = /^[a-z][a-z0-9_]{2,99}$/;

interface ColumnDraft {
  enabled: boolean;
  label: string;
  filterable: boolean;
}

interface CreateDatasetModalProps {
  workspaceId: number;
  onClose: () => void;
  onCreated: () => void;
}

export const CreateDatasetModal: React.FC<CreateDatasetModalProps> = ({ workspaceId, onClose, onCreated }) => {
  const [key, setKey] = useState('');
  const [label, setLabel] = useState('');
  const [columns, setColumns] = useState<Record<string, ColumnDraft>>(() =>
    Object.fromEntries(
      FIXED_COLUMNS.map((c) => [c.key, { enabled: true, label: c.defaultLabel, filterable: true }]),
    ),
  );
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const localErrors: Record<string, string> = {};
    const trimmedKey = key.trim();
    const trimmedLabel = label.trim();

    if (!KEY_REGEX.test(trimmedKey)) {
      localErrors.key = 'Must start with a lowercase letter, 3-100 chars (lowercase letters, numbers, underscores only).';
    }
    if (!trimmedLabel) {
      localErrors.label = 'Dataset label is required.';
    }

    const selectedCols: ColumnMetadata[] = [];
    for (const def of FIXED_COLUMNS) {
      const draft = columns[def.key];
      if (!draft.enabled) continue;
      if (!draft.label.trim()) {
        localErrors[`col.${def.key}`] = `Label required for ${def.key}.`;
      }
      selectedCols.push({
        key: def.key,
        label: draft.label.trim(),
        dataType: def.dataType,
        groupable: def.groupable,
        filterable: draft.filterable,
        allowedAggregations: def.allowedAggregations,
      });
    }
    if (selectedCols.length === 0) {
      localErrors.columns = 'Select at least one column.';
    }

    setFieldErrors(localErrors);
    if (Object.keys(localErrors).length > 0) return;

    setSubmitting(true);
    try {
      await datasetsApi.create(workspaceId, {
        key: trimmedKey,
        label: trimmedLabel,
        columns: selectedCols,
      });
      onCreated();
      onClose();
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setErrorMsg(apiErr.message);
      setFieldErrors(apiErr.fieldErrorMap());
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Create dataset">
      <div className="modal" style={{ maxWidth: 740, maxHeight: '92vh', overflowY: 'auto' }}>
        <div className="row-between">
          <div>
            <h2 style={{ margin: 0, fontSize: '1.2rem' }}>New dataset</h2>
            <p className="muted small" style={{ margin: '0.2rem 0 0' }}>
              Register a sales dataset schema (limit: 5 datasets per workspace).
            </p>
          </div>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        {errorMsg && <div className="alert alert-error">{errorMsg}</div>}

        <form onSubmit={handleSubmit} className="stack">
          <div className="form-grid">
            <div className="field">
              <label htmlFor="ds-key">Dataset key</label>
              <input
                id="ds-key"
                className="input"
                maxLength={100}
                value={key}
                onChange={(e) => setKey(e.target.value)}
                placeholder="e.g. q4_sales"
              />
              <span className="field-hint">Lowercase letters, digits, underscores. Starts with a letter.</span>
              {fieldErrors.key && <span className="field-error">{fieldErrors.key}</span>}
            </div>

            <div className="field">
              <label htmlFor="ds-label">Display label</label>
              <input
                id="ds-label"
                className="input"
                maxLength={150}
                value={label}
                onChange={(e) => setLabel(e.target.value)}
                placeholder="e.g. Q4 Sales"
              />
              {fieldErrors.label && <span className="field-error">{fieldErrors.label}</span>}
            </div>
          </div>

          <div className="stack" style={{ gap: '0.45rem' }}>
            <strong style={{ fontSize: '0.88rem' }}>Columns (fixed SalesRecord schema)</strong>
            {fieldErrors.columns && <span className="field-error">{fieldErrors.columns}</span>}
            <div className="table-wrap">
              <table>
                <thead>
                  <tr>
                    <th style={{ width: 42 }}>Use</th>
                    <th>Key</th>
                    <th>Type</th>
                    <th>Group</th>
                    <th>Calculations</th>
                    <th>Label</th>
                    <th>Filterable</th>
                  </tr>
                </thead>
                <tbody>
                  {FIXED_COLUMNS.map((def) => {
                    const draft = columns[def.key];
                    return (
                      <tr key={def.key}>
                        <td>
                          <input
                            type="checkbox"
                            checked={draft.enabled}
                            onChange={(e) =>
                              setColumns((prev) => ({
                                ...prev,
                                [def.key]: { ...prev[def.key], enabled: e.target.checked },
                              }))
                            }
                          />
                        </td>
                        <td>
                          <code>{def.key}</code>
                        </td>
                        <td>
                          <span className="badge">{def.dataType}</span>
                        </td>
                        <td className="small">{def.groupable ? 'Yes' : 'No'}</td>
                        <td className="small muted">{def.allowedAggregations.join(', ')}</td>
                        <td>
                          <input
                            className="input"
                            style={{ padding: '0.3rem 0.45rem', minWidth: 110 }}
                            value={draft.label}
                            disabled={!draft.enabled}
                            maxLength={100}
                            onChange={(e) =>
                              setColumns((prev) => ({
                                ...prev,
                                [def.key]: { ...prev[def.key], label: e.target.value },
                              }))
                            }
                          />
                          {fieldErrors[`col.${def.key}`] && (
                            <div className="field-error">{fieldErrors[`col.${def.key}`]}</div>
                          )}
                        </td>
                        <td>
                          <input
                            type="checkbox"
                            checked={draft.filterable}
                            disabled={!draft.enabled}
                            onChange={(e) =>
                              setColumns((prev) => ({
                                ...prev,
                                [def.key]: { ...prev[def.key], filterable: e.target.checked },
                              }))
                            }
                          />
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          <div className="row" style={{ justifyContent: 'flex-end', paddingTop: '0.4rem' }}>
            <button type="button" className="btn" onClick={onClose}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Creating…' : 'Create dataset'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
