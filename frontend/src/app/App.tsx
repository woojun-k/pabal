import { Toaster } from '@/shared/ui/toast'
import { TooltipProvider } from '@/shared/ui/tooltip'
import { AppRouter } from './routes/AppRouter'

function App() {
  return (
    <TooltipProvider>
      <Toaster>
        <AppRouter />
      </Toaster>
    </TooltipProvider>
  )
}

export default App
