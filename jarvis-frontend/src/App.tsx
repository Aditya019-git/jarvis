import React from "react";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider, useAuth } from "./context/AuthContext";
import { ThemeProvider } from "./context/ThemeContext";
import { Layout } from "./components/Layout";
import { AuthPage } from "./pages/AuthPage";
import { DashboardPage } from "./pages/DashboardPage";
import { MasterProfilePage } from "./pages/MasterProfilePage";
import { ProfilesPage } from "./pages/ProfilesPage";
import { DocumentsPage } from "./pages/DocumentsPage";
import { ResumeBuilderPage } from "./pages/ResumeBuilderPage";
import { JobsPage } from "./pages/JobsPage";
import { ApplyStudioPage } from "./pages/ApplyStudioPage";
import { ApplicationsPage } from "./pages/ApplicationsPage";
import { ApplicationDetailPage } from "./pages/ApplicationDetailPage";
import { OwnerAdminPage } from "./pages/OwnerAdminPage";

const ProtectedRoutes: React.FC = () => {
  const { user, loading } = useAuth();
  if (loading) {
    return (
      <div className="min-h-screen bg-slate-950 flex items-center justify-center text-slate-400 text-sm">
        Initializing Jarvis...
      </div>
    );
  }
  if (!user) {
    return <Navigate to="/auth" replace />;
  }
  return <Layout />;
};

const OwnerOnly: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { user } = useAuth();
  if (user?.role !== "OWNER") return <Navigate to="/" replace />;
  return <>{children}</>;
};

export const App: React.FC = () => {
  return (
    <ThemeProvider>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/auth" element={<AuthPage />} />
            <Route element={<ProtectedRoutes />}>
              <Route path="/" element={<DashboardPage />} />
              <Route path="/profile-data" element={<MasterProfilePage />} />
              <Route path="/profiles" element={<ProfilesPage />} />
              <Route path="/resume-builder" element={<ResumeBuilderPage />} />
              <Route path="/documents" element={<DocumentsPage />} />
              <Route path="/jobs" element={<JobsPage />} />
              <Route path="/apply" element={<ApplyStudioPage />} />
              <Route path="/applications" element={<ApplicationsPage />} />
              <Route path="/applications/:id" element={<ApplicationDetailPage />} />
              <Route
                path="/admin"
                element={
                  <OwnerOnly>
                    <OwnerAdminPage />
                  </OwnerOnly>
                }
              />
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </ThemeProvider>
  );
};
