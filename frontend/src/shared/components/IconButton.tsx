import type { ComponentProps } from 'react'
import { Button } from '@/shared/ui/button'
import { Tooltip, TooltipContent, TooltipTrigger } from '@/shared/ui/tooltip'

type IconButtonProps = Omit<ComponentProps<typeof Button>, 'aria-label'> & {
  label: string
}

export function IconButton({ label, variant = 'ghost', size = 'icon', ...props }: IconButtonProps) {
  return (
    <Tooltip>
      <TooltipTrigger render={<Button aria-label={label} variant={variant} size={size} {...props} />} />
      <TooltipContent>{label}</TooltipContent>
    </Tooltip>
  )
}
