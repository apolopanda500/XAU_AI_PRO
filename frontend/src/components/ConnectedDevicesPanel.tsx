import { useEffect, useState } from 'react';
import { IconeDispositivo } from './Icones';
type Device = { id: string; name: string; type: string; address: string; state: string };
export default function ConnectedDevicesPanel() {
  const [devices, setDevices] = useState<Device[]>(() => {
    try {
      return JSON.parse(localStorage.getItem('xau-devices') || '[]');
    } catch {
      return [];
    }
  });
  useEffect(() => localStorage.setItem('xau-devices', JSON.stringify(devices)), [devices]);
  const add = () => {
    const name = prompt('Nome do dispositivo');
    if (!name?.trim()) return;
    const address = prompt('IP ou identificador da sessão') || '--';
    setDevices((d) => [
      ...d,
      {
        id: crypto.randomUUID(),
        name: name.trim(),
        type: 'Celular / sessão',
        address,
        state: 'Conectado',
      },
    ]);
  };
  return (
    <div className="card compact-card connected-devices">
      <div className="section-head">
        <div>
          <h2>Dispositivos conectados</h2>
          <span className="muted">Celulares, sessões e IPs autorizados</span>
        </div>
        <button type="button" className="btn sm primary" onClick={add}>
          Adicionar dispositivo
        </button>
      </div>
      {devices.length > 0 && (
        <div className="table-scroll">
          <div className="table-scroll-wrapper"><table className="tbl compact-table">
            <thead>
              <tr>
                <th>Dispositivo</th>
                <th>Tipo</th>
                <th>IP / sessão</th>
                <th>Estado</th>
                <th>Ação</th>
              </tr>
            </thead>
            <tbody>
              {devices.map((d) => (
                <tr key={d.id}>
                  <td>
                    <strong>{d.name}</strong>
                  </td>
                  <td>{d.type}</td>
                  <td className="mono">{d.address}</td>
                  <td>
                    <span className="chip ok">{d.state}</span>
                  </td>
                  <td>
                    <button
                      type="button"
                      className="btn xs danger"
                      onClick={() => setDevices((x) => x.filter((v) => v.id !== d.id))}
                    >
                      Remover
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table></div>
        </div>
      )}
      {!devices.length && (
        <div className="device-empty">
          <IconeDispositivo className="device-empty-icon" />
          <strong>Nenhum dispositivo conectado</strong>
          <small>Adicione um celular ou IP autorizado para acompanhar as sessões.</small>
        </div>
      )}
    </div>
  );
}
