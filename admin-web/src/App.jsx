import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import AdminLayout from './components/AdminLayout.jsx';
import { AuthProvider, ProtectedRoute, PublicOnlyRoute } from './context/AuthContext.jsx';
import AdsPage from './pages/AdsPage.jsx';
import AuditLogsPage from './pages/AuditLogsPage.jsx';
import DeliveriesPage from './pages/DeliveriesPage.jsx';
import IngestionPage from './pages/IngestionPage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import MovieEditorPage from './pages/MovieEditorPage.jsx';
import MoviesListPage from './pages/MoviesListPage.jsx';
import NotificationsPage from './pages/NotificationsPage.jsx';
import OverviewPage from './pages/OverviewPage.jsx';
import UserDetailPage from './pages/UserDetailPage.jsx';
import UsersPage from './pages/UsersPage.jsx';

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route
            path="/login"
            element={
              <PublicOnlyRoute>
                <LoginPage />
              </PublicOnlyRoute>
            }
          />

          <Route
            element={
              <ProtectedRoute>
                <AdminLayout />
              </ProtectedRoute>
            }
          >
            <Route index element={<Navigate to="/overview" replace />} />
            <Route path="/overview" element={<OverviewPage />} />
            <Route path="/movies" element={<MoviesListPage />} />
            <Route path="/movies/new" element={<MovieEditorPage />} />
            <Route path="/movies/:movieId" element={<MovieEditorPage />} />
            <Route path="/ingestion" element={<IngestionPage />} />
            <Route path="/deliveries" element={<DeliveriesPage />} />
            <Route path="/ads" element={<AdsPage />} />
            <Route path="/notifications" element={<NotificationsPage />} />
            <Route path="/users" element={<UsersPage />} />
            <Route path="/users/:userId" element={<UserDetailPage />} />
            <Route path="/audit" element={<AuditLogsPage />} />
          </Route>

          <Route path="*" element={<Navigate to="/overview" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  );
}
