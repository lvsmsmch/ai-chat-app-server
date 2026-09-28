# q7apps.online

Титульная страница домена: список приложений, о себе, контакты, Impressum.
Чистая статика, без сборки.

Деплой:

    rsync -az --delete -e "ssh -i ~/.ssh/do_chat_server" ./ root@161.35.210.53:/var/www/q7apps/ \
      --exclude .git --exclude README.md

nginx: `/etc/nginx/sites-available/q7apps`, корень `/var/www/q7apps`,
сертификат Let's Encrypt на `q7apps.online` и `www.q7apps.online`.
