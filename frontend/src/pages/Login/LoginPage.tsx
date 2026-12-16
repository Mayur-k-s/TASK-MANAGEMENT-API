import { useState, type FormEvent } from 'react';
import { Box, Button, Center, Group, Paper, PasswordInput, Stack, Text, Title } from '@mantine/core';
import { Navigate, useNavigate } from 'react-router';
import { WaveLogoIcon } from '../../components/Sidebar/SidebarIcons';
import { useAuthStore } from '../../store';
import classes from './LoginPage.module.css';

export function LoginPage() {
  const token = useAuthStore((state) => state.token);
  const setToken = useAuthStore((state) => state.setToken);
  const navigate = useNavigate();

  const [value, setValue] = useState('');
  const [error, setError] = useState<string | null>(null);

  if (token) {
    return <Navigate to="/tasks" replace />;
  }

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = value.trim();

    if (!trimmed) {
      setError('Please enter your GoREST token.');
      return;
    }

    setToken(trimmed);
    navigate('/tasks', { replace: true });
  };

  return (
    <Center p="xl" className={classes.page}>
      <Paper withBorder radius="md" p="xl" className={classes.card}>
        <Stack gap="lg">
          <Group gap="xs">
            <Box className={classes.logoMark}>
              <WaveLogoIcon />
            </Box>
            <Text fw={600} size="lg">
              TaskTide
            </Text>
          </Group>

          <Stack gap={4}>
            <Title order={1} size="h3">
              Sign in
            </Title>
            <Text c="dimmed" size="sm">
              Enter your GoREST v3 personal access token for this session.
            </Text>
          </Stack>

          <form onSubmit={handleSubmit} noValidate>
            <Stack gap="md">
              <PasswordInput
                label="GoREST API token"
                placeholder="Paste your token"
                value={value}
                onChange={(event) => {
                  setValue(event.currentTarget.value);
                  if (error) setError(null);
                }}
                error={error}
                required
                autoFocus
              />
              <Button type="submit" fullWidth>
                Sign in
              </Button>
            </Stack>
          </form>
        </Stack>
      </Paper>
    </Center>
  );
}
