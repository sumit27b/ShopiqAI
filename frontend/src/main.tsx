import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router';
import { App } from './App';
import { CompareSelectionProvider } from './hooks/CompareSelection';
import './index.css';

const container = document.getElementById('root');
if (!container) {
  throw new Error('Missing #root element in index.html');
}

createRoot(container).render(
  <StrictMode>
    <BrowserRouter>
      <CompareSelectionProvider>
        <App />
      </CompareSelectionProvider>
    </BrowserRouter>
  </StrictMode>,
);
