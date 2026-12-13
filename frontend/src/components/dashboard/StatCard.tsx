import { Box, Card, CardContent, Typography } from '@mui/material';
import { ReactNode } from 'react';

export function StatCard({ title, value, icon, color = 'primary.main', subtitle }: {
  title: string; value: ReactNode; icon?: ReactNode; color?: string; subtitle?: string;
}) {
  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', height: '100%' }}>
      <CardContent>
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
          <Box>
            <Typography variant="body2" color="text.secondary" gutterBottom>{title}</Typography>
            <Typography variant="h4" fontWeight={700}>{value}</Typography>
            {subtitle && <Typography variant="caption" color="text.secondary">{subtitle}</Typography>}
          </Box>
          {icon && <Box sx={{ color, fontSize: 32 }}>{icon}</Box>}
        </Box>
      </CardContent>
    </Card>
  );
}
