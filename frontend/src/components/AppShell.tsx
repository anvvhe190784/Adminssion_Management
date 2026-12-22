import { useEffect, useState, type ReactNode } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { Bell, BookOpen, Check, Copy, FileText, GraduationCap, LogOut, Menu, ShieldCheck, User, X } from 'lucide-react';
import { getLastTrace, subscribeTrace } from '../api/client';
import type { TraceRecord } from '../api/types';
import { useAuth } from '../context/AuthContext';

export function AppShell({ children }: { children: ReactNode }) {
  const { user, isAuthenticated, isStaff, logout } = useAuth();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);
  const [trace, setTrace] = useState<TraceRecord | null>(() => getLastTrace());
  const [copied, setCopied] = useState(false);

  useEffect(() => subscribeTrace((record) => setTrace(record)), []);

  const handleLogout = async () => {
    await logout();
    setMenuOpen(false);
    navigate('/');
  };

  const handleCopyTrace = () => {
    if (!trace) return;
    navigator.clipboard?.writeText(trace.correlationId).catch(() => undefined);
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  return (
    <div className="app-shell">
      <header className="topbar">
        <div className="topbar-inner">
          <Link to="/" className="brand" onClick={() => setMenuOpen(false)}>
            <span className="brand-seal" aria-hidden="true">
              <GraduationCap size={19} />
            </span>
            <span>Cổng Tuyển Sinh</span>
          </Link>

          <nav className={`nav-links ${menuOpen ? 'open' : ''}`} aria-label="Điều hướng chính">
            <NavLink to="/" end className="nav-link" onClick={() => setMenuOpen(false)}>
              <BookOpen size={16} aria-hidden="true" />
              Ngành đào tạo
            </NavLink>
            {isAuthenticated && (
              <>
                <NavLink to="/applications" className="nav-link" onClick={() => setMenuOpen(false)}>
                  <FileText size={16} aria-hidden="true" />
                  Hồ sơ của tôi
                </NavLink>
                <NavLink to="/notifications" className="nav-link" onClick={() => setMenuOpen(false)}>
                  <Bell size={16} aria-hidden="true" />
                  Thông báo
                </NavLink>
                {isStaff && (
                  <NavLink to="/staff" className="nav-link" onClick={() => setMenuOpen(false)}>
                    <ShieldCheck size={16} aria-hidden="true" />
                    Xét duyệt
                  </NavLink>
                )}
              </>
            )}
          </nav>

          <div className="nav-actions">
            {isAuthenticated && user ? (
              <>
                <NavLink to="/profile" className="nav-link" title={user.email}>
                  <User size={16} aria-hidden="true" />
                  <span>{user.fullName}</span>
                </NavLink>
                <button type="button" className="btn btn-secondary btn-sm" onClick={handleLogout}>
                  <LogOut size={15} aria-hidden="true" />
                  Đăng xuất
                </button>
              </>
            ) : (
              <Link to="/auth" className="btn btn-primary btn-sm">
                Đăng nhập
              </Link>
            )}
            <button
              type="button"
              className="btn btn-ghost mobile-menu-btn"
              aria-label={menuOpen ? 'Đóng menu' : 'Mở menu'}
              aria-expanded={menuOpen}
              onClick={() => setMenuOpen((o) => !o)}
            >
              {menuOpen ? <X size={20} /> : <Menu size={20} />}
            </button>
          </div>
        </div>
      </header>

      <main className="page-main">{children}</main>

      <footer className="trace-footer" aria-label="Thông tin truy vết hệ thống">
        <div className="trace-footer-inner">
          <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <span className="trace-pill">
              <span className={`trace-dot ${trace && trace.status >= 400 ? 'err' : ''}`} aria-hidden="true" />
              <span>X-Correlation-Id: {trace ? trace.correlationId : 'chưa có request'}</span>
            </span>
            {trace && (
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={handleCopyTrace}
                aria-label="Sao chép X-Correlation-Id"
              >
                {copied ? <Check size={14} /> : <Copy size={14} />}
                <span>{copied ? 'Đã copy' : 'Copy'}</span>
              </button>
            )}
          </div>
          <span className="trace-footer-meta mono">
            {trace ? `${trace.method} ${trace.path} · HTTP ${trace.status}` : '06_Admission_Management · API Gateway'}
          </span>
        </div>
      </footer>
    </div>
  );
}
