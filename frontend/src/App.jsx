import { Routes, Route } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext.jsx'
import Header from './components/Header.jsx'
import AuthDialog from './components/AuthDialog.jsx'
import MatchesPage from './pages/MatchesPage.jsx'
import MatchCentrePage from './pages/MatchCentrePage.jsx'
import AdminPage from './pages/AdminPage.jsx'

export default function App() {
  return (
    <AuthProvider>
      <Header />
      <main>
        <Routes>
          <Route path="/" element={<MatchesPage />} />
          <Route path="/matches/:id" element={<MatchCentrePage />} />
          <Route path="/admin" element={<AdminPage />} />
          <Route path="*" element={<p className="panel on">Page not found.</p>} />
        </Routes>
      </main>
      <AuthDialog />
    </AuthProvider>
  )
}
