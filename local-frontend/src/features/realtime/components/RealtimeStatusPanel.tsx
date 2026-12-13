import { Alert, AlertDescription } from '@/shared/ui/alert'
import { Button } from '@/shared/ui/button'
import { Card, CardAction, CardContent, CardDescription, CardHeader, CardTitle } from '@/shared/ui/card'
import { useRealtimeStore } from '../realtimeStore'

export function RealtimeStatusPanel() {
  const { status, error, subscriptionIds, connect, disconnect } = useRealtimeStore()

  return (
    <Card>
      <CardHeader>
        <CardDescription>실시간 연결</CardDescription>
        <CardTitle>
          <h2>{status}</h2>
        </CardTitle>
        <CardAction className="flex gap-2">
          <Button variant="outline" size="sm" onClick={connect}>
            Connect
          </Button>
          <Button variant="outline" size="sm" onClick={() => void disconnect()}>
            Disconnect
          </Button>
        </CardAction>
      </CardHeader>
      <CardContent className="flex flex-col gap-4">
        <p className="text-sm text-muted-foreground">{subscriptionIds.length} subscriptions</p>
        {error && (
          <Alert variant="destructive">
            <AlertDescription>{error.message}</AlertDescription>
          </Alert>
        )}
      </CardContent>
    </Card>
  )
}
