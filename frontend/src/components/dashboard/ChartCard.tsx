import { Card, CardContent, Typography } from '@mui/material';
import { ReactNode } from 'react';

export function ChartCard({ title, children, height = 300 }: { title: string; children: ReactNode; height?: number }) {
  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', height: '100%' }}>
      <CardContent>
        <Typography variant="subtitle1" fontWeight={600} gutterBottom>{title}</Typography>
        <div style={{ width: '100%', height }}>{children}</div>
      </CardContent>
    </Card>
  );
}
